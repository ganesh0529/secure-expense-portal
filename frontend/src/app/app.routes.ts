import { Routes } from '@angular/router';
import { authGuard, roleGuard } from './auth/auth.guard';
import { Home } from './pages/home';

export const routes: Routes = [
  { path: '', component: Home },
  {
    path: 'token',
    canActivate: [authGuard],
    loadComponent: () => import('./pages/token-inspector').then((m) => m.TokenInspector),
  },
  {
    path: 'expenses',
    canActivate: [roleGuard('USER')],
    loadComponent: () => import('./pages/my-expenses').then((m) => m.MyExpenses),
  },
  {
    path: 'approvals',
    canActivate: [roleGuard('MANAGER')],
    loadComponent: () => import('./pages/team-approvals').then((m) => m.TeamApprovals),
  },
  {
    path: 'admin/users',
    canActivate: [roleGuard('ADMIN')],
    loadComponent: () => import('./pages/admin-users').then((m) => m.AdminUsers),
  },
  {
    path: 'admin/audit',
    canActivate: [roleGuard('ADMIN')],
    loadComponent: () => import('./pages/audit-log').then((m) => m.AuditLog),
  },
  { path: 'forbidden', loadComponent: () => import('./pages/forbidden').then((m) => m.Forbidden) },
  { path: '**', redirectTo: '' },
];
