import { AuthConfig } from 'angular-oauth2-oidc';
import { environment } from '../../environments/environment';

/**
 * STEP 1 of the auth flow (see README): OpenID Connect settings for the Angular app.
 */
export const authConfig: AuthConfig = {
  // Keycloak realm URL. The library downloads `${issuer}/.well-known/openid-configuration`
  // to discover the login, token, logout and key URLs.
  issuer: environment.keycloak.issuer,
  clientId: environment.keycloak.clientId,

  // Where Keycloak sends the browser back after login, with ?code=...&state=...
  redirectUri: window.location.origin + '/',
  postLogoutRedirectUri: window.location.origin + '/',

  // 'code' = Authorization Code flow. The library adds PKCE automatically: it creates a random
  // code_verifier, sends only its SHA-256 hash (code_challenge) with the login redirect, and proves
  // it owns the verifier when exchanging the code. A stolen code is useless without the verifier.
  responseType: 'code',

  // openid = give me an ID token. profile/email = include name and email claims.
  scope: 'openid profile email',

  // We renew tokens with the refresh token (no hidden iframe), see setupAutomaticSilentRefresh().
  useSilentRefresh: false,
  // Refresh when 75% of the access token's lifetime has passed.
  timeoutFactor: 0.75,

  // Clean ?code=&state= out of the address bar after login.
  clearHashAfterLogin: true,

  // HTTPS is required except on localhost. Never set this to false in production.
  requireHttps: 'remoteOnly',

  // The library checks the ID token's signature, "iss", "aud", "nonce" and expiry.
  strictDiscoveryDocumentValidation: true,
  showDebugInformation: false,
};
