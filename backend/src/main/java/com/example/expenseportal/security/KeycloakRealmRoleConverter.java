package com.example.expenseportal.security;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * STEP 4 of the auth flow (see README): turn JWT claims into Spring Security authorities.
 *
 * <p>Keycloak puts realm roles in a nested claim:
 * <pre>
 * "realm_access": { "roles": ["USER", "MANAGER", "offline_access", ...] }
 * </pre>
 * Spring Security does not know this format. By default it only reads the "scope" claim and creates
 * authorities like SCOPE_email. This converter maps every realm role to ROLE_&lt;name&gt; so that
 * {@code @PreAuthorize("hasRole('MANAGER')")} works (hasRole adds the ROLE_ prefix for you).
 */
public class KeycloakRealmRoleConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    /** Only these roles mean something to our app. Keycloak's built-in roles are ignored. */
    static final List<String> APP_ROLES = List.of("USER", "MANAGER", "ADMIN");

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        Map<String, Object> realmAccess = jwt.getClaimAsMap("realm_access");
        if (realmAccess == null || !(realmAccess.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        Stream<GrantedAuthority> roleAuthorities = roles.stream()
                .map(Object::toString)
                .filter(APP_ROLES::contains)
                .map(role -> new SimpleGrantedAuthority("ROLE_" + role));

        // Keep the scopes too (SCOPE_openid, SCOPE_email ...) so hasAuthority('SCOPE_x') also works.
        Stream<GrantedAuthority> scopeAuthorities = jwt.getClaimAsString("scope") == null
                ? Stream.empty()
                : Stream.of(jwt.getClaimAsString("scope").split(" "))
                        .map(scope -> new SimpleGrantedAuthority("SCOPE_" + scope));

        return Stream.concat(roleAuthorities, scopeAuthorities).toList();
    }
}
