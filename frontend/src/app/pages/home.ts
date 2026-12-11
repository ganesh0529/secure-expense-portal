import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { AuthService } from '../auth/auth.service';

@Component({
  selector: 'app-home',
  imports: [RouterLink],
  template: `
    @if (!auth.isLoggedIn()) {
      <section class="card">
        <h1>Secure Expense Portal</h1>
        <p>
          A learning app for OAuth 2.0, OpenID Connect and JWTs between Angular and Spring Boot,
          with Keycloak as the identity provider.
        </p>
        <button class="primary" (click)="auth.login('/')">Log in with Keycloak</button>
        <p class="muted">You'll be redirected to Keycloak. This app never sees your password.</p>
      </section>
      <section class="card">
        <h2>Demo accounts</h2>
        <p class="muted">Every password is <code>Passw0rd!</code> (demo only).</p>
        <table>
          <thead><tr><th>User</th><th>Roles</th><th>Department</th><th>Try this</th></tr></thead>
          <tbody>
            <tr><td>alice</td><td>USER</td><td>engineering</td><td>Submit an expense</td></tr>
            <tr><td>bob</td><td>USER</td><td>sales</td><td>Try to open Alice's expense by id</td></tr>
            <tr><td>maria</td><td>USER, MANAGER</td><td>engineering</td><td>Approve Alice's expense</td></tr>
            <tr><td>sam</td><td>USER, MANAGER</td><td>sales</td><td>Try to approve an engineering expense</td></tr>
            <tr><td>adam</td><td>USER, ADMIN</td><td>it</td><td>Change roles, read the audit log</td></tr>
          </tbody>
        </table>
      </section>
    } @else {
      <section class="card">
        <h1>Hi {{ auth.username() }}</h1>
        <p>
          Your roles: <strong>{{ auth.roles().join(', ') || 'none' }}</strong>,
          department: <strong>{{ auth.department() || 'none' }}</strong>.
        </p>
        <ul class="links">
          <li><a routerLink="/token">Token inspector and API playground</a>: see your JWT and what the API allows.</li>
          @if (auth.hasAnyRole('USER')) {
            <li><a routerLink="/expenses">My expenses</a>: submit and track your own expenses.</li>
          }
          @if (auth.hasAnyRole('MANAGER')) {
            <li><a routerLink="/approvals">Team approvals</a>: approve or reject your department's expenses.</li>
          }
          @if (auth.hasAnyRole('ADMIN')) {
            <li><a routerLink="/admin/users">Users and roles</a> and <a routerLink="/admin/audit">audit log</a>.</li>
          }
        </ul>
      </section>
    }
  `,
})
export class Home {
  protected readonly auth = inject(AuthService);
}
