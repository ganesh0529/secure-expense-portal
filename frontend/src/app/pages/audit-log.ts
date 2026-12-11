import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { ApiService } from '../api/api.service';
import { errorMessage } from '../api/errors';
import { AuditEvent, KeycloakEvent } from '../api/models';

@Component({
  selector: 'app-audit-log',
  imports: [DatePipe],
  template: `
    <section class="card">
      <h1>Audit log (from the API)</h1>
      @if (error()) { <p class="error">{{ error() }}</p> }
      <table>
        <thead><tr><th>When</th><th>Who</th><th>Action</th><th>Target</th><th>Details</th><th>IP</th></tr></thead>
        <tbody>
          @for (e of events(); track e.id) {
            <tr [class.alert]="e.action === 'ACCESS_DENIED' || e.action === 'AUTHENTICATION_FAILED'">
              <td>{{ e.occurredAt | date: 'medium' }}</td>
              <td>{{ e.actor ?? 'anonymous' }}</td>
              <td>{{ e.action }}</td>
              <td>{{ e.target }}</td>
              <td>{{ e.details }}</td>
              <td>{{ e.sourceIp }}</td>
            </tr>
          }
        </tbody>
      </table>
      <div class="pager">
        <button (click)="load(page() - 1)" [disabled]="page() === 0">Newer</button>
        <span>Page {{ page() + 1 }}</span>
        <button (click)="load(page() + 1)" [disabled]="(page() + 1) * 25 >= total()">Older</button>
      </div>
    </section>

    <section class="card">
      <h2>Login events (from Keycloak)</h2>
      <p class="muted">Logins happen at Keycloak, not in our API, so Keycloak records them.</p>
      <table>
        <thead><tr><th>When</th><th>Type</th><th>User</th><th>Client</th><th>Error</th><th>IP</th></tr></thead>
        <tbody>
          @for (e of loginEvents(); track $index) {
            <tr [class.alert]="!!e.error">
              <td>{{ e.time | date: 'medium' }}</td>
              <td>{{ e.type }}</td>
              <td>{{ e.details?.['username'] ?? e.userId }}</td>
              <td>{{ e.clientId }}</td>
              <td>{{ e.error }}</td>
              <td>{{ e.ipAddress }}</td>
            </tr>
          }
        </tbody>
      </table>
    </section>
  `,
})
export class AuditLog {
  private readonly api = inject(ApiService);
  protected readonly events = signal<AuditEvent[]>([]);
  protected readonly loginEvents = signal<KeycloakEvent[]>([]);
  protected readonly page = signal(0);
  protected readonly total = signal(0);
  protected readonly error = signal('');

  constructor() {
    this.load(0);
    this.api.loginEvents().subscribe({
      next: (events) => this.loginEvents.set(events),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  protected load(page: number): void {
    this.api.audit(page).subscribe({
      next: (result) => {
        this.events.set(result.items);
        this.page.set(result.page);
        this.total.set(result.totalItems);
      },
      error: (e) => this.error.set(errorMessage(e)),
    });
  }
}
