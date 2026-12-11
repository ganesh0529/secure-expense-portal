package com.example.expenseportal.expense;

import java.util.List;

import com.example.expenseportal.expense.ExpenseDtos.CreateExpenseRequest;
import com.example.expenseportal.expense.ExpenseDtos.DecisionRequest;
import com.example.expenseportal.expense.ExpenseDtos.ExpenseResponse;
import com.example.expenseportal.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * STEP 5 of the auth flow (see README): method security.
 *
 * <p>Each endpoint states WHO may call it, right next to the code:
 * <ul>
 *   <li>{@code hasRole('X')}: role-based access control (RBAC), roles come from the JWT.</li>
 *   <li>{@code @expenseSecurity.canDecide(#id, authentication)}: calls a Spring bean with the
 *       method argument {@code id} and the current user, for object-level checks.</li>
 *   <li>{@code @PostAuthorize}: runs AFTER the method and can inspect {@code returnObject}.</li>
 * </ul>
 * If the expression is false, Spring throws AccessDeniedException before (or instead of returning)
 * the result, and the client gets 403.
 */
@RestController
@RequestMapping("/api/expenses")
public class ExpenseController {

    private final ExpenseService service;

    public ExpenseController(ExpenseService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('USER')")
    public ExpenseResponse create(@Valid @RequestBody CreateExpenseRequest request,
                                  Authentication authentication, HttpServletRequest http) {
        return service.create(request, CurrentUser.from(authentication), http.getRemoteAddr());
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('USER')")
    public List<ExpenseResponse> mine(Authentication authentication) {
        return service.findMine(CurrentUser.from(authentication));
    }

    /** Loads first, then checks: the owner, a manager of that department, or an admin may see it. */
    @GetMapping("/{id}")
    @PostAuthorize("@expenseSecurity.canView(returnObject, authentication)")
    public ExpenseResponse get(@PathVariable Long id) {
        return service.findById(id);
    }

    /** Only the owner, and only while the expense is still pending. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('USER') and @expenseSecurity.canWithdraw(#id, authentication)")
    public void withdraw(@PathVariable Long id, Authentication authentication, HttpServletRequest http) {
        service.withdraw(id, CurrentUser.from(authentication), http.getRemoteAddr());
    }

    @GetMapping("/team/pending")
    @PreAuthorize("hasRole('MANAGER')")
    public List<ExpenseResponse> teamPending(Authentication authentication) {
        return service.findPendingForTeam(CurrentUser.from(authentication));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('MANAGER') and @expenseSecurity.canDecide(#id, authentication)")
    public ExpenseResponse approve(@PathVariable Long id, @Valid @RequestBody(required = false) DecisionRequest body,
                                   Authentication authentication, HttpServletRequest http) {
        return service.decide(id, ExpenseStatus.APPROVED, body == null ? null : body.comment(),
                CurrentUser.from(authentication), http.getRemoteAddr());
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('MANAGER') and @expenseSecurity.canDecide(#id, authentication)")
    public ExpenseResponse reject(@PathVariable Long id, @Valid @RequestBody(required = false) DecisionRequest body,
                                  Authentication authentication, HttpServletRequest http) {
        return service.decide(id, ExpenseStatus.REJECTED, body == null ? null : body.comment(),
                CurrentUser.from(authentication), http.getRemoteAddr());
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public List<ExpenseResponse> all() {
        return service.findAll();
    }
}
