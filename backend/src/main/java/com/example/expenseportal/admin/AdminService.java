package com.example.expenseportal.admin;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.example.expenseportal.audit.AuditAction;
import com.example.expenseportal.audit.AuditService;
import com.example.expenseportal.security.CurrentUser;

import org.springframework.stereotype.Service;

@Service
public class AdminService {

    public static final List<String> APP_ROLES = List.of("USER", "MANAGER", "ADMIN");

    public record UserSummary(String id, String username, String email, String firstName, String lastName,
                              boolean enabled, String department, List<String> roles) {
    }

    private final KeycloakAdminClient keycloak;
    private final AuditService auditService;

    public AdminService(KeycloakAdminClient keycloak, AuditService auditService) {
        this.keycloak = keycloak;
        this.auditService = auditService;
    }

    public List<UserSummary> listUsers() {
        return keycloak.listUsers().stream()
                .filter(u -> !String.valueOf(u.get("username")).startsWith("service-account-"))
                .map(u -> {
                    String id = String.valueOf(u.get("id"));
                    List<String> roles = keycloak.realmRolesOf(id).stream().filter(APP_ROLES::contains).sorted().toList();
                    return new UserSummary(id, str(u.get("username")), str(u.get("email")), str(u.get("firstName")),
                            str(u.get("lastName")), Boolean.TRUE.equals(u.get("enabled")), department(u), roles);
                })
                .toList();
    }

    public List<String> updateRoles(String userId, Set<String> requestedRoles, CurrentUser admin, String sourceIp) {
        if (!APP_ROLES.containsAll(requestedRoles)) {
            throw new IllegalArgumentException("Roles must be a subset of " + APP_ROLES);
        }
        // Guard rail: an admin can't lock themselves out by removing their own ADMIN role.
        if (userId.equals(admin.id()) && !requestedRoles.contains("ADMIN")) {
            throw new IllegalStateException("You cannot remove your own ADMIN role");
        }
        Set<String> current = new HashSet<>(keycloak.realmRolesOf(userId));
        current.retainAll(APP_ROLES);

        List<Map<String, Object>> toAdd = requestedRoles.stream().filter(r -> !current.contains(r))
                .map(keycloak::roleByName).toList();
        List<Map<String, Object>> toRemove = current.stream().filter(r -> !requestedRoles.contains(r))
                .map(keycloak::roleByName).toList();
        if (!toAdd.isEmpty()) {
            keycloak.addRealmRoles(userId, toAdd);
        }
        if (!toRemove.isEmpty()) {
            keycloak.removeRealmRoles(userId, toRemove);
        }
        auditService.record(admin.username(), sourceIp, AuditAction.ROLES_CHANGED, "user:" + userId,
                "from " + current.stream().sorted().toList() + " to " + requestedRoles.stream().sorted().toList());
        return requestedRoles.stream().sorted().toList();
    }

    public List<Map<String, Object>> loginEvents() {
        return keycloak.loginEvents(100);
    }

    @SuppressWarnings("unchecked")
    private static String department(Map<String, Object> user) {
        if (user.get("attributes") instanceof Map<?, ?> attributes
                && attributes.get("department") instanceof List<?> values && !values.isEmpty()) {
            return String.valueOf(values.getFirst());
        }
        return null;
    }

    private static String str(Object value) {
        return value == null ? null : value.toString();
    }
}
