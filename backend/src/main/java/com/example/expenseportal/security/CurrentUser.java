package com.example.expenseportal.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * The parts of the access token our business code needs, read in one place.
 *
 * @param id         the "sub" claim: Keycloak's stable user id. Use this (not the username) as the owner key.
 * @param username   the "preferred_username" claim, for display only
 * @param department custom claim added by a Keycloak protocol mapper from the user's "department" attribute
 */
public record CurrentUser(String id, String username, String department) {

    public static CurrentUser from(Authentication authentication) {
        if (!(authentication instanceof JwtAuthenticationToken token)) {
            throw new IllegalStateException("Expected a JWT authentication but got " + authentication);
        }
        Jwt jwt = token.getToken();
        return new CurrentUser(
                jwt.getSubject(),
                jwt.getClaimAsString("preferred_username"),
                jwt.getClaimAsString("department"));
    }
}
