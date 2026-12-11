import { TestBed } from '@angular/core/testing';
import { ActivatedRouteSnapshot, Router, RouterStateSnapshot, UrlTree, provideRouter } from '@angular/router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { roleGuard } from './auth.guard';
import { AppRole, AuthService } from './auth.service';

describe('roleGuard', () => {
  let roles: AppRole[];
  let loggedIn: boolean;
  const login = vi.fn();

  beforeEach(() => {
    roles = [];
    loggedIn = true;
    login.mockReset();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: AuthService,
          useValue: {
            isLoggedIn: () => loggedIn,
            hasAnyRole: (...wanted: AppRole[]) => wanted.some((r) => roles.includes(r)),
            login,
          },
        },
      ],
    });
  });

  const run = (...wanted: AppRole[]) =>
    TestBed.runInInjectionContext(() =>
      roleGuard(...wanted)({} as ActivatedRouteSnapshot, { url: '/approvals' } as RouterStateSnapshot),
    );

  it('allows a user with the role', () => {
    roles = ['MANAGER'];
    expect(run('MANAGER')).toBe(true);
  });

  it('sends a user without the role to /forbidden', () => {
    roles = ['USER'];
    const result = run('MANAGER') as UrlTree;
    expect(TestBed.inject(Router).serializeUrl(result)).toBe('/forbidden');
  });

  it('starts the login when not logged in', () => {
    loggedIn = false;
    expect(run('MANAGER')).toBe(false);
    expect(login).toHaveBeenCalledWith('/approvals');
  });
});
