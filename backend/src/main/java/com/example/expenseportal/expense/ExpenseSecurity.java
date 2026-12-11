package com.example.expenseportal.expense;

import com.example.expenseportal.expense.ExpenseDtos.ExpenseResponse;
import com.example.expenseportal.security.CurrentUser;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Object-level ("is this MY expense?") rules, called from SpEL in @PreAuthorize / @PostAuthorize:
 *
 * <pre>
 * &#64;PreAuthorize("hasRole('MANAGER') and @expenseSecurity.canDecide(#id, authentication)")
 * </pre>
 *
 * Roles alone are not enough. Every USER has the USER role, so "hasRole('USER')" can't stop Alice
 * from reading Bob's expense by changing the id in the URL. That bug class is called IDOR / Broken
 * Object Level Authorization, and it is number 1 in the OWASP API Security Top 10.
 */
@Component("expenseSecurity")
public class ExpenseSecurity {

    private final ExpenseRepository repository;

    public ExpenseSecurity(ExpenseRepository repository) {
        this.repository = repository;
    }

    /** True if the logged-in user submitted this expense. */
    @Transactional(readOnly = true)
    public boolean isOwner(Long expenseId, Authentication authentication) {
        String userId = CurrentUser.from(authentication).id();
        return repository.findById(expenseId)
                .map(expense -> expense.getOwnerId().equals(userId))
                .orElse(false);
    }

    /** True if the owner can still withdraw it: own expense and not decided yet. */
    @Transactional(readOnly = true)
    public boolean canWithdraw(Long expenseId, Authentication authentication) {
        String userId = CurrentUser.from(authentication).id();
        return repository.findById(expenseId)
                .map(e -> e.getOwnerId().equals(userId) && e.getStatus() == ExpenseStatus.PENDING)
                .orElse(false);
    }

    /**
     * A manager may decide on an expense only if it belongs to their department and it is not
     * their own (separation of duties: nobody approves their own spending).
     */
    @Transactional(readOnly = true)
    public boolean canDecide(Long expenseId, Authentication authentication) {
        CurrentUser manager = CurrentUser.from(authentication);
        return repository.findById(expenseId)
                .map(e -> !e.getOwnerId().equals(manager.id())
                        && e.getDepartment().equals(manager.department()))
                .orElse(false);
    }

    /** Used by @PostAuthorize after the expense was loaded: owner, a manager of that department, or an admin. */
    public boolean canView(ExpenseResponse expense, Authentication authentication) {
        if (expense == null) {
            return false;
        }
        CurrentUser user = CurrentUser.from(authentication);
        boolean isAdmin = hasRole(authentication, "ADMIN");
        boolean isManagerOfDepartment = hasRole(authentication, "MANAGER")
                && expense.department().equals(user.department());
        return expense.ownerId().equals(user.id()) || isManagerOfDepartment || isAdmin;
    }

    private static boolean hasRole(Authentication authentication, String role) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_" + role));
    }
}
