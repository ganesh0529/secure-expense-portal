import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { AppRole, AuthService } from './auth.service';

/**
 * Route guards decide which PAGES to show. They are a UX feature, not security: anyone can edit
 * the JavaScript in their browser and open any page. Real protection is @PreAuthorize on the API.
 */
export const authGuard: CanActivateFn = (_route, state) => {
  const auth = inject(AuthService);
  if (auth.isLoggedIn()) {
    return true;
  }
  auth.login(state.url);
  return false;
};

/** Usage in routes: canActivate: [roleGuard('MANAGER')] */
export function roleGuard(...roles: AppRole[]): CanActivateFn {
  return (_route, state) => {
    const auth = inject(AuthService);
    if (!auth.isLoggedIn()) {
      auth.login(state.url);
      return false;
    }
    return auth.hasAnyRole(...roles) ? true : inject(Router).createUrlTree(['/forbidden']);
  };
}
