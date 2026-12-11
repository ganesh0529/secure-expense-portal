package com.example.expenseportal.expense;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import com.example.expenseportal.audit.AuditService;
import com.example.expenseportal.config.AppSecurityProperties;
import com.example.expenseportal.config.SecurityConfig;
import com.example.expenseportal.expense.ExpenseDtos.ExpenseResponse;
import com.example.expenseportal.security.RestSecurityHandlers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * These tests are the best way to learn @PreAuthorize: each one sends a fake, already-validated
 * JWT with certain roles/claims (via {@code jwt()}) and checks whether the API answers 200, 401 or 403.
 * The real ExpenseSecurity bean runs; only the database and the service are mocked.
 */
@WebMvcTest(ExpenseController.class)
@Import({SecurityConfig.class, RestSecurityHandlers.class, ExpenseSecurity.class})
@EnableConfigurationProperties(AppSecurityProperties.class)
@TestPropertySource(properties = {
        "app.security.allowed-origins=http://localhost:4200",
        "app.security.rate-limit.requests-per-minute=1000"})
class ExpenseControllerSecurityTest {

    static final String ALICE_ID = "11111111-alice";
    static final String BOB_ID = "22222222-bob";
    static final String MARIA_ID = "33333333-maria";

    @Autowired MockMvc mvc;
    @MockitoBean ExpenseService expenseService;
    @MockitoBean ExpenseRepository expenseRepository;
    @MockitoBean AuditService auditService;
    @MockitoBean JwtDecoder jwtDecoder; // not used: jwt() bypasses decoding, but the filter chain needs the bean

    /** Alice (USER, engineering) owns expense 1. Bob (USER, sales) owns expense 2. */
    @BeforeEach
    void data() {
        given(expenseRepository.findById(1L)).willReturn(Optional.of(expense(ALICE_ID, "alice", "engineering")));
        given(expenseRepository.findById(2L)).willReturn(Optional.of(expense(BOB_ID, "bob", "sales")));
        given(expenseService.findById(1L)).willReturn(ExpenseResponse.from(expense(ALICE_ID, "alice", "engineering")));
    }

    static JwtRequestPostProcessor user(String id, String username, String department, String... roles) {
        return jwt().jwt(j -> j.subject(id).claim("preferred_username", username).claim("department", department))
                .authorities(java.util.Arrays.stream(roles).<org.springframework.security.core.GrantedAuthority>map(r -> new SimpleGrantedAuthority("ROLE_" + r)).toList());
    }

    static Expense expense(String ownerId, String owner, String department) {
        return new Expense("Taxi", null, new BigDecimal("25.00"), ExpenseCategory.TRAVEL, LocalDate.now(),
                ownerId, owner, department);
    }

    @Nested
    class Authentication {

        @Test
        void noTokenGives401WithBearerChallenge() throws Exception {
            mvc.perform(get("/api/expenses/mine"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().exists("WWW-Authenticate"));
        }

        @Test
        void securityHeadersAreSent() throws Exception {
            mvc.perform(get("/api/expenses/mine").with(user(ALICE_ID, "alice", "engineering", "USER")))
                    .andExpect(status().isOk())
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(header().string("X-Frame-Options", "DENY"))
                    .andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'"));
        }
    }

    @Nested
    class RoleChecks {

        @Test
        void userCanCreateExpense() throws Exception {
            mvc.perform(post("/api/expenses").with(user(ALICE_ID, "alice", "engineering", "USER"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"title":"Taxi","amount":25.00,"category":"TRAVEL","expenseDate":"2026-01-10"}"""))
                    .andExpect(status().isCreated());
        }

        @Test
        void invalidInputIsRejectedWith400() throws Exception {
            mvc.perform(post("/api/expenses").with(user(ALICE_ID, "alice", "engineering", "USER"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"title":"","amount":-5,"category":"TRAVEL","expenseDate":"2999-01-01"}"""))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void tokenWithoutUserRoleCannotCreateExpense() throws Exception {
            mvc.perform(post("/api/expenses").with(user(ALICE_ID, "alice", "engineering"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"title":"Taxi","amount":25.00,"category":"TRAVEL","expenseDate":"2026-01-10"}"""))
                    .andExpect(status().isForbidden());
        }

        @Test
        void userCannotSeeTeamQueue() throws Exception {
            mvc.perform(get("/api/expenses/team/pending").with(user(ALICE_ID, "alice", "engineering", "USER")))
                    .andExpect(status().isForbidden());
        }

        @Test
        void managerCanSeeTeamQueue() throws Exception {
            given(expenseService.findPendingForTeam(any())).willReturn(List.of());
            mvc.perform(get("/api/expenses/team/pending").with(user(MARIA_ID, "maria", "engineering", "USER", "MANAGER")))
                    .andExpect(status().isOk());
        }

        @Test
        void onlyAdminCanListAllExpenses() throws Exception {
            mvc.perform(get("/api/expenses").with(user(MARIA_ID, "maria", "engineering", "MANAGER")))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/expenses").with(user("admin-id", "adam", "it", "ADMIN")))
                    .andExpect(status().isOk());
        }
    }

    @Nested
    class OwnershipChecks {

        @Test
        void ownerCanReadOwnExpense() throws Exception {
            mvc.perform(get("/api/expenses/1").with(user(ALICE_ID, "alice", "engineering", "USER")))
                    .andExpect(status().isOk());
        }

        @Test
        void otherUserCannotReadSomeoneElsesExpenseByChangingTheId() throws Exception {
            mvc.perform(get("/api/expenses/1").with(user(BOB_ID, "bob", "sales", "USER")))
                    .andExpect(status().isForbidden());
        }

        @Test
        void otherUserCannotWithdrawSomeoneElsesExpense() throws Exception {
            mvc.perform(delete("/api/expenses/1").with(user(BOB_ID, "bob", "sales", "USER")))
                    .andExpect(status().isForbidden());
            verify(expenseService, never()).withdraw(any(), any(), anyString());
        }

        @Test
        void managerCanApproveInOwnDepartment() throws Exception {
            mvc.perform(post("/api/expenses/1/approve").with(user(MARIA_ID, "maria", "engineering", "USER", "MANAGER")))
                    .andExpect(status().isOk());
            verify(expenseService).decide(eq(1L), eq(ExpenseStatus.APPROVED), any(), any(), anyString());
        }

        @Test
        void managerCannotApproveOtherDepartment() throws Exception {
            mvc.perform(post("/api/expenses/2/approve").with(user(MARIA_ID, "maria", "engineering", "USER", "MANAGER")))
                    .andExpect(status().isForbidden());
        }

        @Test
        void managerCannotApproveOwnExpense() throws Exception {
            given(expenseRepository.findById(3L)).willReturn(Optional.of(expense(MARIA_ID, "maria", "engineering")));
            mvc.perform(post("/api/expenses/3/approve").with(user(MARIA_ID, "maria", "engineering", "USER", "MANAGER")))
                    .andExpect(status().isForbidden());
        }
    }
}
