import { JsonPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../api/api.service';
import { MeResponse } from '../api/models';
import { AuthService } from '../auth/auth.service';
import { decodeJwtPart } from '../auth/jwt';

const STATUS_TEXT: Record<number, string> = {
  400: 'Bad Request', 401: 'Unauthorized', 403: 'Forbidden', 404: 'Not Found', 409: 'Conflict', 429: 'Too Many Requests',
};

interface PlaygroundCall {
  label: string;
  method: 'GET' | 'POST' | 'DELETE';
  path: string;
  rule: string;
  body?: unknown;
}

@Component({
  selector: 'app-token-inspector',
  imports: [JsonPipe, FormsModule],
  template: `
    <section class="card">
      <h1>Token inspector</h1>
      <p>
        Access token expires in <strong>{{ secondsLeft() }}s</strong>.
        The app refreshes it automatically at 75% of its lifetime using the refresh token.
      </p>
      <button (click)="refresh()">Refresh now</button>
      <button (click)="loadMe()">Ask the API who I am (GET /api/me)</button>
      @if (refreshMessage()) { <p class="muted">{{ refreshMessage() }}</p> }
    </section>

    <div class="grid">
      <section class="card">
        <h2>Access token (sent to the API)</h2>
        <p class="muted">Look for <code>realm_access.roles</code>, <code>aud</code>, <code>department</code>, <code>exp</code>.</p>
        <h3>Header</h3>
        <pre>{{ accessHeader() | json }}</pre>
        <h3>Payload</h3>
        <pre>{{ auth.accessTokenClaims() | json }}</pre>
      </section>
      <section class="card">
        <h2>ID token (for the app only)</h2>
        <p class="muted">Proves who logged in. Never send it to an API as a credential.</p>
        <pre>{{ idClaims() | json }}</pre>
        <h2>Refresh token</h2>
        <p class="muted">
          Kept by the app and sent only to Keycloak to get new access tokens. Keycloak rotates it on
          every use, and a reused old one is rejected.
        </p>
        <pre>{{ hasRefreshToken() ? '(present, value hidden)' : '(none)' }}</pre>
        @if (me()) {
          <h2>What the backend sees</h2>
          <pre>{{ me() | json }}</pre>
        }
      </section>
    </div>

    <section class="card">
      <h2>API playground</h2>
      <p>
        Call endpoints with your current token and watch the API answer 2xx, 401, 403 or 404.
        Log in as different demo users and compare.
      </p>
      <label>Expense id for the id-based calls <input type="number" [(ngModel)]="expenseId" min="1" /></label>
      <table>
        <thead><tr><th>Call</th><th>Rule on the backend</th><th></th><th>Result</th></tr></thead>
        <tbody>
          @for (call of calls(); track call.label) {
            <tr>
              <td><code>{{ call.method }} {{ call.path }}</code></td>
              <td><code>{{ call.rule }}</code></td>
              <td><button (click)="run(call)">Send</button></td>
              <td><span [class]="statusClass(results()[call.label])">{{ results()[call.label] ?? '' }}</span></td>
            </tr>
          }
        </tbody>
      </table>
    </section>
  `,
})
export class TokenInspector {
  protected readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);

  protected readonly now = signal(Date.now());
  protected readonly secondsLeft = computed(() =>
    Math.max(0, Math.round((this.auth.accessTokenExpiresAt() - this.now()) / 1000)),
  );
  protected readonly accessHeader = computed(() => {
    this.auth.accessTokenClaims(); // re-evaluate when the token changes
    return decodeJwtPart(this.auth.getAccessToken(), 0);
  });
  protected readonly idClaims = computed(() => {
    this.auth.accessTokenClaims();
    return decodeJwtPart(this.auth.rawIdToken(), 1);
  });
  protected readonly hasRefreshToken = computed(() => {
    this.auth.accessTokenClaims();
    return this.auth.rawRefreshToken() !== null;
  });
  protected readonly me = signal<MeResponse | null>(null);
  protected readonly refreshMessage = signal('');
  protected readonly results = signal<Record<string, string>>({});
  protected expenseId = 1;

  protected readonly calls = signal<PlaygroundCall[]>([
    { label: 'mine', method: 'GET', path: '/expenses/mine', rule: "hasRole('USER')" },
    { label: 'one', method: 'GET', path: '/expenses/{id}', rule: '@PostAuthorize: owner, dept manager or admin' },
    { label: 'team', method: 'GET', path: '/expenses/team/pending', rule: "hasRole('MANAGER')" },
    { label: 'approve', method: 'POST', path: '/expenses/{id}/approve', rule: "hasRole('MANAGER') and canDecide(#id)", body: {} },
    { label: 'withdraw', method: 'DELETE', path: '/expenses/{id}', rule: "hasRole('USER') and canWithdraw(#id)" },
    { label: 'all', method: 'GET', path: '/expenses', rule: "hasRole('ADMIN')" },
    { label: 'users', method: 'GET', path: '/admin/users', rule: "hasRole('ADMIN') on the class" },
  ]);

  constructor() {
    const timer = setInterval(() => this.now.set(Date.now()), 1000);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  protected async refresh(): Promise<void> {
    try {
      await this.auth.refreshNow();
      this.refreshMessage.set('Got a new access token (and a new, rotated refresh token).');
    } catch {
      this.refreshMessage.set('Refresh failed: the refresh token expired or was revoked.');
    }
  }

  protected loadMe(): void {
    this.api.me().subscribe({ next: (me) => this.me.set(me) });
  }

  protected run(call: PlaygroundCall): void {
    const path = call.path.replace('{id}', String(this.expenseId));
    this.api.raw(call.method, path, call.body).subscribe({
      next: () => this.setResult(call.label, '2xx OK'),
      error: (e: HttpErrorResponse) => this.setResult(call.label, `${e.status} ${STATUS_TEXT[e.status] ?? ''}`),
    });
  }

  protected statusClass(result: string | undefined): string {
    if (!result) return '';
    return result.startsWith('2') ? 'badge ok' : 'badge error';
  }

  private setResult(label: string, value: string): void {
    this.results.update((r) => ({ ...r, [label]: value }));
  }
}
