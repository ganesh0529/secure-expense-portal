import { HttpErrorResponse } from '@angular/common/http';

/** Turns an API error (RFC 9457 problem+json) into a message for the user. */
export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) {
      return 'Cannot reach the API. Is the backend running on port 8080?';
    }
    if (error.status === 403) {
      return '403 Forbidden: the API refused this action for your account.';
    }
    if (error.status === 429) {
      return '429 Too Many Requests: you hit the rate limit, wait a moment.';
    }
    const problem = error.error as { detail?: string; errors?: Record<string, string> } | null;
    if (problem?.errors) {
      return Object.entries(problem.errors).map(([field, msg]) => `${field}: ${msg}`).join(', ');
    }
    return problem?.detail ?? `${error.status} ${error.statusText}`;
  }
  return 'Unexpected error';
}
