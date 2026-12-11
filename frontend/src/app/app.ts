import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './auth/auth.service';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <header class="topbar">
      <a routerLink="/" class="brand">Secure Expense Portal</a>
      @if (auth.isLoggedIn()) {
        <!-- Menu items are hidden by role for convenience only. The API enforces the real rules. -->
        <nav>
          <a routerLink="/token" routerLinkActive="active">Token inspector</a>
          @if (auth.hasAnyRole('USER')) { <a routerLink="/expenses" routerLinkActive="active">My expenses</a> }
          @if (auth.hasAnyRole('MANAGER')) { <a routerLink="/approvals" routerLinkActive="active">Approvals</a> }
          @if (auth.hasAnyRole('ADMIN')) {
            <a routerLink="/admin/users" routerLinkActive="active">Users</a>
            <a routerLink="/admin/audit" routerLinkActive="active">Audit log</a>
          }
        </nav>
        <div class="user">
          <span>{{ auth.username() }} ({{ auth.roles().join(', ') }})</span>
          <button (click)="auth.logout()">Log out</button>
        </div>
      } @else {
        <button class="primary" (click)="auth.login('/')">Log in</button>
      }
    </header>
    <main>
      <router-outlet />
    </main>
  `,
})
export class App {
  protected readonly auth = inject(AuthService);
}
