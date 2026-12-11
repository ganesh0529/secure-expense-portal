package com.example.expenseportal.me;

import java.time.Instant;
import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Learning endpoint: shows what the BACKEND sees after validating your token, so you can compare it
 * with the raw token the frontend holds (Token Inspector page).
 */
@RestController
@RequestMapping("/api/me")
public class MeController {

    public record MeResponse(String username, String subject, String department, String issuer,
                             List<String> audience, String authorizedParty, Instant issuedAt, Instant expiresAt,
                             List<String> authorities) {
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public MeResponse me(JwtAuthenticationToken authentication) {
        var jwt = authentication.getToken();
        return new MeResponse(
                authentication.getName(),
                jwt.getSubject(),
                jwt.getClaimAsString("department"),
                jwt.getIssuer() == null ? null : jwt.getIssuer().toString(),
                jwt.getAudience(),
                jwt.getClaimAsString("azp"),
                jwt.getIssuedAt(),
                jwt.getExpiresAt(),
                authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority).sorted().toList());
    }
}
