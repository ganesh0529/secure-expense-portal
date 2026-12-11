import { Component, inject, signal } from '@angular/core';
import { ApiService } from '../api/api.service';
import { errorMessage } from '../api/errors';
import { UserSummary } from '../api/models';

const ROLES = ['USER', 'MANAGER', 'ADMIN'];

@Component({
  selector: 'app-admin-users',
  template: `
    <section class="card">
      <h1>Users and roles</h1>
      <p class="muted">
        Roles are stored in Keycloak. A change shows up in the user's NEXT access token, so it can take
        up to 5 minutes (the token lifetime) to apply. That's the trade-off of self-contained JWTs.
      </p>
      @if (message()) { <p class="ok-text">{{ message() }}</p> }
      @if (error()) { <p class="error">{{ error() }}</p> }
      <table>
        <thead><tr><th>User</th><th>Email</th><th>Department</th>
          @for (role of roles; track role) { <th>{{ role }}</th> }
          <th></th></tr></thead>
        <tbody>
          @for (u of users(); track u.id) {
            <tr>
              <td>{{ u.username }}</td>
              <td>{{ u.email }}</td>
              <td>{{ u.department }}</td>
              @for (role of roles; track role) {
                <td><input type="checkbox" [checked]="u.roles.includes(role)" (change)="toggle(u, role)" /></td>
              }
              <td><button (click)="save(u)">Save</button></td>
            </tr>
          }
        </tbody>
      </table>
    </section>
  `,
})
export class AdminUsers {
  private readonly api = inject(ApiService);
  protected readonly roles = ROLES;
  protected readonly users = signal<UserSummary[]>([]);
  protected readonly error = signal('');
  protected readonly message = signal('');

  constructor() {
    this.api.users().subscribe({
      next: (users) => this.users.set(users),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  protected toggle(user: UserSummary, role: string): void {
    user.roles = user.roles.includes(role) ? user.roles.filter((r) => r !== role) : [...user.roles, role];
  }

  protected save(user: UserSummary): void {
    this.error.set('');
    this.message.set('');
    this.api.updateRoles(user.id, user.roles).subscribe({
      next: (roles) => this.message.set(`Saved ${user.username}: ${roles.join(', ') || 'no roles'}`),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }
}
