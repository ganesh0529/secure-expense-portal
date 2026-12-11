import { provideHttpClient, withInterceptors } from '@angular/common/http';
import {
  ApplicationConfig,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
} from '@angular/core';
import { provideRouter } from '@angular/router';
import { OAuthStorage, provideOAuthClient } from 'angular-oauth2-oidc';
import { routes } from './app.routes';
import { authInterceptor } from './auth/auth.interceptor';
import { AuthService } from './auth/auth.service';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    provideRouter(routes),
    provideHttpClient(withInterceptors([authInterceptor])),
    provideOAuthClient(),
    // Where tokens are kept. sessionStorage is per tab and cleared when the tab closes, and it
    // survives the redirect to Keycloak (needed for the PKCE verifier). It is still readable by any
    // script on the page, so XSS = token theft. That's why the app has a strict CSP (see nginx.conf)
    // and why high-security apps use the Backend-for-Frontend pattern (see README).
    { provide: OAuthStorage, useFactory: () => sessionStorage },
    // Finish the login (or restore the session) before the first route is rendered.
    provideAppInitializer(() => inject(AuthService).init()),
  ],
};
