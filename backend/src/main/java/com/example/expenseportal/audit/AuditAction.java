package com.example.expenseportal.audit;

public enum AuditAction {
    EXPENSE_CREATED,
    EXPENSE_WITHDRAWN,
    EXPENSE_APPROVED,
    EXPENSE_REJECTED,
    ROLES_CHANGED,
    ACCESS_DENIED,
    AUTHENTICATION_FAILED,
    RATE_LIMITED
}
