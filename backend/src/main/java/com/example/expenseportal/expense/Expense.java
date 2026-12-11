package com.example.expenseportal.expense;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "expense")
public class Expense {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(length = 1000)
    private String description;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExpenseCategory category;

    @Column(nullable = false)
    private LocalDate expenseDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ExpenseStatus status = ExpenseStatus.PENDING;

    /** Keycloak user id ("sub" claim) of the owner. Ownership checks compare against this. */
    @Column(nullable = false, length = 64)
    private String ownerId;

    @Column(nullable = false, length = 100)
    private String ownerUsername;

    /** Copied from the owner's token when submitting. Managers only see their own department. */
    @Column(nullable = false, length = 50)
    private String department;

    @Column(nullable = false)
    private Instant submittedAt;

    private String decidedBy;
    private Instant decidedAt;

    @Column(length = 500)
    private String decisionComment;

    /** Optimistic locking: two managers deciding at the same time can't overwrite each other. */
    @Version
    private long version;

    protected Expense() {
    }

    public Expense(String title, String description, BigDecimal amount, ExpenseCategory category,
                   LocalDate expenseDate, String ownerId, String ownerUsername, String department) {
        this.title = title;
        this.description = description;
        this.amount = amount;
        this.category = category;
        this.expenseDate = expenseDate;
        this.ownerId = ownerId;
        this.ownerUsername = ownerUsername;
        this.department = department;
        this.submittedAt = Instant.now();
    }

    public void decide(ExpenseStatus decision, String managerUsername, String comment) {
        if (status != ExpenseStatus.PENDING) {
            throw new IllegalStateException("Only pending expenses can be approved or rejected");
        }
        this.status = decision;
        this.decidedBy = managerUsername;
        this.decidedAt = Instant.now();
        this.decisionComment = comment;
    }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public BigDecimal getAmount() { return amount; }
    public ExpenseCategory getCategory() { return category; }
    public LocalDate getExpenseDate() { return expenseDate; }
    public ExpenseStatus getStatus() { return status; }
    public String getOwnerId() { return ownerId; }
    public String getOwnerUsername() { return ownerUsername; }
    public String getDepartment() { return department; }
    public Instant getSubmittedAt() { return submittedAt; }
    public String getDecidedBy() { return decidedBy; }
    public Instant getDecidedAt() { return decidedAt; }
    public String getDecisionComment() { return decisionComment; }
}
