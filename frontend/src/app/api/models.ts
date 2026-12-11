export type ExpenseStatus = 'PENDING' | 'APPROVED' | 'REJECTED';
export type ExpenseCategory = 'TRAVEL' | 'MEALS' | 'EQUIPMENT' | 'TRAINING' | 'OTHER';
export const EXPENSE_CATEGORIES: ExpenseCategory[] = ['TRAVEL', 'MEALS', 'EQUIPMENT', 'TRAINING', 'OTHER'];

export interface Expense {
  id: number;
  title: string;
  description: string | null;
  amount: number;
  category: ExpenseCategory;
  expenseDate: string;
  status: ExpenseStatus;
  ownerId: string;
  ownerUsername: string;
  department: string;
  submittedAt: string;
  decidedBy: string | null;
  decidedAt: string | null;
  decisionComment: string | null;
}

export interface CreateExpense {
  title: string;
  description: string | null;
  amount: number;
  category: ExpenseCategory;
  expenseDate: string;
}

export interface UserSummary {
  id: string;
  username: string;
  email: string | null;
  firstName: string | null;
  lastName: string | null;
  enabled: boolean;
  department: string | null;
  roles: string[];
}

export interface AuditEvent {
  id: number;
  occurredAt: string;
  actor: string | null;
  sourceIp: string | null;
  action: string;
  target: string | null;
  details: string | null;
}

export interface AuditPage {
  items: AuditEvent[];
  page: number;
  size: number;
  totalItems: number;
}

export interface KeycloakEvent {
  time: number;
  type: string;
  clientId?: string;
  userId?: string;
  ipAddress?: string;
  error?: string;
  details?: Record<string, string>;
}

export interface MeResponse {
  username: string;
  subject: string;
  department: string | null;
  issuer: string;
  audience: string[];
  authorizedParty: string;
  issuedAt: string;
  expiresAt: string;
  authorities: string[];
}
