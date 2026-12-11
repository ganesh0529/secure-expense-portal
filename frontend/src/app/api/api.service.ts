import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { environment } from '../../environments/environment';
import { AuditPage, CreateExpense, Expense, KeycloakEvent, MeResponse, UserSummary } from './models';

/** Typed calls to the Spring Boot API. The interceptor adds the token; nothing here deals with auth. */
@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly base = environment.apiUrl;

  me(): Observable<MeResponse> {
    return this.http.get<MeResponse>(`${this.base}/me`);
  }

  myExpenses(): Observable<Expense[]> {
    return this.http.get<Expense[]>(`${this.base}/expenses/mine`);
  }

  createExpense(expense: CreateExpense): Observable<Expense> {
    return this.http.post<Expense>(`${this.base}/expenses`, expense);
  }

  withdrawExpense(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/expenses/${id}`);
  }

  teamPending(): Observable<Expense[]> {
    return this.http.get<Expense[]>(`${this.base}/expenses/team/pending`);
  }

  decide(id: number, decision: 'approve' | 'reject', comment: string | null): Observable<Expense> {
    return this.http.post<Expense>(`${this.base}/expenses/${id}/${decision}`, { comment });
  }

  users(): Observable<UserSummary[]> {
    return this.http.get<UserSummary[]>(`${this.base}/admin/users`);
  }

  updateRoles(userId: string, roles: string[]): Observable<string[]> {
    return this.http.put<string[]>(`${this.base}/admin/users/${encodeURIComponent(userId)}/roles`, { roles });
  }

  audit(page = 0, size = 25): Observable<AuditPage> {
    return this.http.get<AuditPage>(`${this.base}/admin/audit`, { params: { page, size } });
  }

  loginEvents(): Observable<KeycloakEvent[]> {
    return this.http.get<KeycloakEvent[]>(`${this.base}/admin/login-events`);
  }

  /** Used by the API playground to call any endpoint and show the raw status code. */
  raw(method: 'GET' | 'POST' | 'DELETE', path: string, body?: unknown): Observable<unknown> {
    return this.http.request(method, `${this.base}${path}`, { body });
  }
}
