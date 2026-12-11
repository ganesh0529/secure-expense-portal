package com.example.expenseportal.expense;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data derives the SQL from the method names and always binds values as parameters,
 * so user input can never change the shape of the query (no SQL injection).
 * Never build SQL by concatenating strings, e.g. "... where owner = '" + name + "'".
 */
public interface ExpenseRepository extends JpaRepository<Expense, Long> {

    List<Expense> findByOwnerIdOrderBySubmittedAtDesc(String ownerId);

    List<Expense> findByDepartmentAndStatusAndOwnerIdNotOrderBySubmittedAtAsc(
            String department, ExpenseStatus status, String excludedOwnerId);

    List<Expense> findAllByOrderBySubmittedAtDesc();
}
