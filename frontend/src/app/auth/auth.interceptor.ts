import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, throwError } from 'rxjs';
import { environment } from '../../environments/environment';
import { AuthService } from './auth.service';

/**
 * Adds "Authorization: Bearer <access token>" to calls to OUR API, and only to our API.
 * Sending the token to every URL would leak it to third parties (analytics, CDNs ...).
 */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  const auth = inject(AuthService);
  const isApiCall = request.url.startsWith(environment.apiUrl);
  const token = auth.getAccessToken();

  const outgoing = isApiCall && token
    ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
    : request;

  return next(outgoing).pipe(
    catchError((error: HttpErrorResponse) => {
      // 401 = the API does not accept our token (expired, revoked, missing): log in again.
      if (isApiCall && error.status === 401) {
        auth.login();
      }
      return throwError(() => error);
    }),
  );
};
