package com.example.expenseportal.security;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakRealmRoleConverterTest {

    private final KeycloakRealmRoleConverter converter = new KeycloakRealmRoleConverter();

    @Test
    void mapsKeycloakRealmRolesToSpringRolesAndIgnoresBuiltInRoles() {
        Jwt jwt = token(Map.of("realm_access", Map.of("roles", List.of("USER", "MANAGER", "offline_access",
                "default-roles-expense-portal")), "scope", "openid email"));

        assertThat(converter.convert(jwt)).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_USER", "ROLE_MANAGER", "SCOPE_openid", "SCOPE_email");
    }

    @Test
    void tokenWithoutRolesGetsNoRoles() {
        assertThat(converter.convert(token(Map.of("sub", "x")))).isEmpty();
    }

    private static Jwt token(Map<String, Object> claims) {
        return Jwt.withTokenValue("t").header("alg", "RS256").claims(c -> c.putAll(claims))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
    }
}
