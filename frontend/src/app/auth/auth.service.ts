import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { OAuthService } from 'angular-oauth2-oidc';
import { authConfig } from './auth.config';
import { decodeJwtPart } from './jwt';

export type AppRole = 'USER' | 'MANAGER' | 'ADMIN';

/**
 * Small wrapper around angular-oauth2-oidc that exposes the login state as signals.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly oauth = inject(OAuthService);
  private readonly router = inject(Router);

  /** Changes every time a token is received, refreshed or removed. */
  private readonly accessToken = signal<string | null>(null);

  readonly isLoggedIn = computed(() => this.accessToken() !== null);
  readonly accessTokenClaims = computed(() => decodeJwtPart(this.accessToken(), 1));
  readonly username = computed(() => (this.accessTokenClaims()?.['preferred_username'] as string) ?? '');
  readonly department = computed(() => (this.accessTokenClaims()?.['department'] as string) ?? '');

  /** Keycloak puts realm roles in realm_access.roles. Used for UX only: the backend enforces. */
  readonly roles = computed<AppRole[]>(() => {
    const realmAccess = this.accessTokenClaims()?.['realm_access'] as { roles?: string[] } | undefined;
    return (realmAccess?.roles ?? []).filter((r): r is AppRole => ['USER', 'MANAGER', 'ADMIN'].includes(r));
  });

  /**
   * STEP 2 of the auth flow, runs once when the app starts (see app.config.ts):
   *  - loads Keycloak's discovery document and signing keys,
   *  - if the URL contains ?code=..., exchanges the code (+ PKCE verifier) for tokens,
   *  - starts the timer that refreshes the access token before it expires.
   */
  async init(): Promise<void> {
    this.oauth.configure(authConfig);
    this.oauth.events.subscribe((event) => {
      this.syncToken();
      if (event.type === 'token_refresh_error' || event.type === 'session_terminated') {
        // Refresh token expired or was revoked (e.g. logout in another tab): start over.
        this.oauth.logOut(true);
        this.syncToken();
      }
    });
    this.oauth.setupAutomaticSilentRefresh();
    const returningFromKeycloak = /[?&](code|state|iss|error)=/.test(window.location.search);
    try {
      await this.oauth.loadDiscoveryDocumentAndTryLogin();
    } catch (error) {
      console.error('Could not reach Keycloak. Is it running on ' + authConfig.issuer + '?', error);
    }
    this.syncToken();

    // After login, go back to the page the user originally wanted (stored in the OAuth "state").
    const target = this.oauth.state ? decodeURIComponent(this.oauth.state) : null;
    if (returningFromKeycloak) {
      // Remove ?code=&state=&iss= from the address bar so they don't end up in history or bookmarks.
      const safeTarget = target && target.startsWith('/') && !target.startsWith('//') ? target : '/';
      await this.router.navigateByUrl(this.isLoggedIn() ? safeTarget : '/', { replaceUrl: true });
    }
  }

  /** Redirects the browser to the Keycloak login page. The app never sees the password. */
  login(returnUrl: string = this.router.url): void {
    // The library URL-encodes this "additional state" and appends it to the random OAuth state.
    this.oauth.initCodeFlow(returnUrl);
  }

  /**
   * Logout = revoke the refresh token at Keycloak AND end the Keycloak SSO session
   * (RP-initiated logout with id_token_hint), then clear tokens from storage.
   */
  async logout(): Promise<void> {
    try {
      await this.oauth.revokeTokenAndLogout();
    } catch {
      this.oauth.logOut();
    }
  }

  async refreshNow(): Promise<void> {
    await this.oauth.refreshToken();
    this.syncToken();
  }

  hasAnyRole(...roles: AppRole[]): boolean {
    return roles.some((role) => this.roles().includes(role));
  }

  getAccessToken(): string | null {
    return this.oauth.hasValidAccessToken() ? this.oauth.getAccessToken() : null;
  }

  rawIdToken(): string | null {
    return this.oauth.getIdToken() || null;
  }

  rawRefreshToken(): string | null {
    return this.oauth.getRefreshToken() || null;
  }

  accessTokenExpiresAt(): number {
    return this.oauth.getAccessTokenExpiration();
  }

  private syncToken(): void {
    this.accessToken.set(this.oauth.hasValidAccessToken() ? this.oauth.getAccessToken() : null);
  }
}
