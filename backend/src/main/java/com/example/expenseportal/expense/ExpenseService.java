package com.example.expenseportal.expense;

import java.util.List;

import com.example.expenseportal.audit.AuditAction;
import com.example.expenseportal.audit.AuditService;
import com.example.expenseportal.common.NotFoundException;
import com.example.expenseportal.expense.ExpenseDtos.CreateExpenseRequest;
import com.example.expenseportal.expense.ExpenseDtos.ExpenseResponse;
import com.example.expenseportal.security.CurrentUser;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business logic. Authorization is checked before these methods run (see the @PreAuthorize
 * annotations in ExpenseController), so this class can focus on the rules of the domain.
 */
@Service
public class ExpenseService {

    private final ExpenseRepository repository;
    private final AuditService auditService;

    public ExpenseService(ExpenseRepository repository, AuditService auditService) {
        this.repository = repository;
        this.auditService = auditService;
    }

    @Transactional
    public ExpenseResponse create(CreateExpenseRequest request, CurrentUser user, String sourceIp) {
        if (user.department() == null || user.department().isBlank()) {
            throw new IllegalStateException("Your account has no department, ask an admin to set one in Keycloak");
        }
        // Owner and department come from the verified token, never from the request body.
        Expense expense = repository.save(new Expense(request.title().strip(), request.description(),
                request.amount(), request.category(), request.expenseDate(),
                user.id(), user.username(), user.department()));
        auditService.record(user.username(), sourceIp, AuditAction.EXPENSE_CREATED,
                "expense:" + expense.getId(), request.amount() + " " + request.category());
        return ExpenseResponse.from(expense);
    }

    @Transactional(readOnly = true)
    public List<ExpenseResponse> findMine(CurrentUser user) {
        return repository.findByOwnerIdOrderBySubmittedAtDesc(user.id()).stream()
                .map(ExpenseResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ExpenseResponse findById(Long id) {
        return repository.findById(id).map(ExpenseResponse::from)
                .orElseThrow(() -> new NotFoundException("Expense " + id + " not found"));
    }

    @Transactional(readOnly = true)
    public List<ExpenseResponse> findPendingForTeam(CurrentUser manager) {
        return repository.findByDepartmentAndStatusAndOwnerIdNotOrderBySubmittedAtAsc(
                        manager.department(), ExpenseStatus.PENDING, manager.id())
                .stream().map(ExpenseResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ExpenseResponse> findAll() {
        return repository.findAllByOrderBySubmittedAtDesc().stream().map(ExpenseResponse::from).toList();
    }

    @Transactional
    public ExpenseResponse decide(Long id, ExpenseStatus decision, String comment, CurrentUser manager,
                                  String sourceIp) {
        Expense expense = repository.findById(id)
                .orElseThrow(() -> new NotFoundException("Expense " + id + " not found"));
        expense.decide(decision, manager.username(), comment);
        auditService.record(manager.username(), sourceIp,
                decision == ExpenseStatus.APPROVED ? AuditAction.EXPENSE_APPROVED : AuditAction.EXPENSE_REJECTED,
                "expense:" + id, "owner=" + expense.getOwnerUsername() + " amount=" + expense.getAmount());
        return ExpenseResponse.from(expense);
    }

    @Transactional
    public void withdraw(Long id, CurrentUser user, String sourceIp) {
        repository.deleteById(id);
        auditService.record(user.username(), sourceIp, AuditAction.EXPENSE_WITHDRAWN, "expense:" + id, null);
    }
}
