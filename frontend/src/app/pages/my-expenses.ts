import { CurrencyPipe, DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ApiService } from '../api/api.service';
import { errorMessage } from '../api/errors';
import { EXPENSE_CATEGORIES, Expense, ExpenseCategory } from '../api/models';

@Component({
  selector: 'app-my-expenses',
  imports: [ReactiveFormsModule, CurrencyPipe, DatePipe],
  template: `
    <section class="card">
      <h1>Submit an expense</h1>
      <!-- Client-side validation is for a good UX. The backend validates again with Bean Validation. -->
      <form [formGroup]="form" (ngSubmit)="submit()" class="form">
        <label>Title <input formControlName="title" maxlength="120" /></label>
        <label>Amount <input type="number" formControlName="amount" step="0.01" min="0.01" /></label>
        <label>Category
          <select formControlName="category">
            @for (c of categories; track c) { <option [value]="c">{{ c }}</option> }
          </select>
        </label>
        <label>Date <input type="date" formControlName="expenseDate" /></label>
        <label class="wide">Description <textarea formControlName="description" maxlength="1000"></textarea></label>
        <button class="primary" type="submit" [disabled]="form.invalid || saving()">Submit</button>
      </form>
      @if (error()) { <p class="error">{{ error() }}</p> }
    </section>

    <section class="card">
      <h2>My expenses</h2>
      @if (expenses().length === 0) { <p class="muted">Nothing submitted yet.</p> }
      @else {
        <table>
          <thead><tr><th>#</th><th>Title</th><th>Amount</th><th>Date</th><th>Status</th><th>Decision</th><th></th></tr></thead>
          <tbody>
            @for (e of expenses(); track e.id) {
              <tr>
                <td>{{ e.id }}</td>
                <!-- Interpolation {{ }} escapes HTML, so a title like <script> is shown as text (no XSS). -->
                <td>{{ e.title }}</td>
                <td>{{ e.amount | currency }}</td>
                <td>{{ e.expenseDate | date }}</td>
                <td><span class="badge" [class]="'badge ' + e.status.toLowerCase()">{{ e.status }}</span></td>
                <td>{{ e.decidedBy ? e.decidedBy + (e.decisionComment ? ': ' + e.decisionComment : '') : '' }}</td>
                <td>
                  @if (e.status === 'PENDING') { <button (click)="withdraw(e)">Withdraw</button> }
                </td>
              </tr>
            }
          </tbody>
        </table>
      }
    </section>
  `,
})
export class MyExpenses {
  private readonly api = inject(ApiService);
  protected readonly categories = EXPENSE_CATEGORIES;
  protected readonly expenses = signal<Expense[]>([]);
  protected readonly error = signal('');
  protected readonly saving = signal(false);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    title: ['', [Validators.required, Validators.maxLength(120)]],
    amount: [0, [Validators.required, Validators.min(0.01), Validators.max(100000)]],
    category: ['TRAVEL' as ExpenseCategory, Validators.required],
    expenseDate: [new Date().toISOString().substring(0, 10), Validators.required],
    description: ['', Validators.maxLength(1000)],
  });

  constructor() {
    this.load();
  }

  protected submit(): void {
    this.saving.set(true);
    this.error.set('');
    const value = this.form.getRawValue();
    this.api.createExpense({ ...value, description: value.description || null }).subscribe({
      next: () => {
        this.form.reset();
        this.saving.set(false);
        this.load();
      },
      error: (e) => {
        this.error.set(errorMessage(e));
        this.saving.set(false);
      },
    });
  }

  protected withdraw(expense: Expense): void {
    this.api.withdrawExpense(expense.id).subscribe({
      next: () => this.load(),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }

  private load(): void {
    this.api.myExpenses().subscribe({
      next: (list) => this.expenses.set(list),
      error: (e) => this.error.set(errorMessage(e)),
    });
  }
}
