package com.example.expenseportal.expense;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

/**
 * Request and response shapes. We never bind requests straight onto the JPA entity: otherwise a
 * client could send {"status":"APPROVED","ownerId":"someone-else"} (mass assignment).
 * The request record only has the fields a user is allowed to set.
 */
public final class ExpenseDtos {

    private ExpenseDtos() {
    }

    public record CreateExpenseRequest(
            @NotBlank @Size(max = 120) String title,
            @Size(max = 1000) String description,
            @NotNull @DecimalMin("0.01") @DecimalMax("100000.00") @Digits(integer = 10, fraction = 2) BigDecimal amount,
            @NotNull ExpenseCategory category,
            @NotNull @PastOrPresent LocalDate expenseDate) {
    }

    public record DecisionRequest(@Size(max = 500) String comment) {
    }

    public record ExpenseResponse(
            Long id, String title, String description, BigDecimal amount, ExpenseCategory category,
            LocalDate expenseDate, ExpenseStatus status, String ownerId, String ownerUsername, String department,
            Instant submittedAt, String decidedBy, Instant decidedAt, String decisionComment) {

        public static ExpenseResponse from(Expense e) {
            return new ExpenseResponse(e.getId(), e.getTitle(), e.getDescription(), e.getAmount(), e.getCategory(),
                    e.getExpenseDate(), e.getStatus(), e.getOwnerId(), e.getOwnerUsername(), e.getDepartment(),
                    e.getSubmittedAt(), e.getDecidedBy(), e.getDecidedAt(), e.getDecisionComment());
        }
    }
}
