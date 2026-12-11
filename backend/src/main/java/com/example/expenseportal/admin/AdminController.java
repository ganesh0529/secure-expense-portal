package com.example.expenseportal.admin;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.example.expenseportal.admin.AdminService.UserSummary;
import com.example.expenseportal.audit.AuditEvent;
import com.example.expenseportal.audit.AuditService;
import com.example.expenseportal.security.CurrentUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * A class-level @PreAuthorize applies to every method: all admin endpoints need ROLE_ADMIN.
 */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    public record UpdateRolesRequest(@NotNull @Size(max = 3) Set<String> roles) {
    }

    public record AuditPage(List<AuditEvent> items, int page, int size, long totalItems) {
    }

    private final AdminService adminService;
    private final AuditService auditService;

    public AdminController(AdminService adminService, AuditService auditService) {
        this.adminService = adminService;
        this.auditService = auditService;
    }

    @GetMapping("/users")
    public List<UserSummary> users() {
        return adminService.listUsers();
    }

    @PutMapping("/users/{userId}/roles")
    public List<String> updateRoles(@PathVariable String userId, @Valid @RequestBody UpdateRolesRequest request,
                                    Authentication authentication, HttpServletRequest http) {
        return adminService.updateRoles(userId, request.roles(), CurrentUser.from(authentication), http.getRemoteAddr());
    }

    @GetMapping("/audit")
    public AuditPage audit(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "25") int size) {
        int safeSize = Math.clamp(size, 1, 100); // never let a client ask for a million rows
        Page<AuditEvent> result = auditService.latest(PageRequest.of(Math.max(0, page), safeSize));
        return new AuditPage(result.getContent(), result.getNumber(), result.getSize(), result.getTotalElements());
    }

    @GetMapping("/login-events")
    public List<Map<String, Object>> loginEvents() {
        return adminService.loginEvents();
    }
}
