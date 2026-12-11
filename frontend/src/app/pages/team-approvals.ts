import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../api/api.service';
import { errorMessage } from '../api/errors';
import { Expense } from '../api/models';
import { AuthService } from '../auth/auth.service';

@Component({
  selector: 'app-team-approvals',
  imports: [CurrencyPipe, DatePipe, FormsModule],
  template: `
    <section class="card">
      <h1>Pending expenses in {{ auth.department() }}</h1>
      <p class="muted">
        The API only lists your department and never your own expenses (separation of duties).
        Approving checks the same rules again with &#64;PreAuthorize.
      </p>
      @if (error()) { <p class="error">{{ error() }}</p> }
      @if (pending().length === 0) { <p class="muted">Nothing to review.</p> }
      @else {
        <table>
          <thead><tr><th>#</th><th>Employee</th><th>Title</th><th>Amount</th><th>Date</th><th>Comment</th><th></th></tr></thead>
          <tbody>
            @for (e of pending(); track e.id) {
              <tr>
                <td>{{ e.id }}</td>
                <td>{{ e.ownerUsername }}</td>
                <td>{{ e.title }}</td>
                <td>{{ e.amount | currency }}</td>
                <td>{{ e.expenseDate | date }}</td>
                <td><input [(ngModel)]="comments[e.id]" maxlength="500" placeholder="optional" /></td>
                <td class="actions">
                  <button class="primary" (click)="decide(e, 'approve')">Approve</button>
                  <button class="danger" (click)="decide(e, 'reject')">Reject</button>
                </td>
              </tr>
            }
          </tbody>
        </table>
      }
    </section>
  `,
})
export class TeamApprovals {
  protected readonly auth = inject(AuthService);
  private readonly api = inject(ApiService);
  protected readonly pending = signal<Expense[]>([]);
  protected readonly error = signal('');
  protected comments: Record<number, string> = {};

  constructor() {
    this.load();
  }

  protected decide(expense: Expense, decision: 'approve' | 'reject'): void {
    this.api.decide(expense.id, decision, this.comments[expense.id] || null).subscribe({
      next: () => this.load(),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  private load(): void {
    this.api.teamPending().subscribe({
      next: (list) => this.pending.set(list),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }
}
