package com.example.expenseportal.config;

import java.time.Duration;
import java.util.List;

import com.example.expenseportal.audit.AuditService;
import com.example.expenseportal.ratelimit.RateLimitFilter;
import com.example.expenseportal.security.KeycloakRealmRoleConverter;
import com.example.expenseportal.security.RestSecurityHandlers;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * The whole HTTP security setup of the API in one place. Read it top to bottom; every line maps
 * to a section of the README.
 */
@Configuration
@EnableMethodSecurity // turns on @PreAuthorize / @PostAuthorize (prePostEnabled is true by default)
public class SecurityConfig {

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, RestSecurityHandlers handlers,
                                    AppSecurityProperties properties, AuditService auditService) throws Exception {
        http
                // CORS: the Angular app runs on another origin (localhost:4200), so the browser asks
                // "may this origin call you?" first (preflight). Allowed origins come from config.
                .cors(cors -> {})

                // CSRF protection is for cookie-based sessions: the browser sends cookies automatically,
                // so a malicious site could trigger requests "as you". We use an Authorization: Bearer
                // header that JavaScript must attach on purpose, and no session cookie, so CSRF can't
                // happen here. If you switch to cookies (e.g. a BFF), turn CSRF protection back on!
                .csrf(csrf -> csrf.disable())

                // No HttpSession: every request must carry its own token (stateless API).
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // URL-level rules (coarse). Fine-grained rules live in @PreAuthorize on each method.
                // Deny by default: anything not listed is closed.
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        // Spring Boot forwards unhandled errors to /error; let it render the (safe) error body.
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/api/**").authenticated()
                        .anyRequest().denyAll())

                // STEP 3 of the auth flow: validate the "Authorization: Bearer <jwt>" header.
                // Spring downloads Keycloak's public keys (JWKS), checks the signature, "exp", "iss"
                // and "aud" (see application.yml), then calls our converter to build the authorities.
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(handlers)
                        .accessDeniedHandler(handlers))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(handlers)
                        .accessDeniedHandler(handlers))

                // Security headers. Even a JSON API should send them (defense in depth).
                .headers(headers -> headers
                        // An API never serves HTML, so allow nothing to load and nobody to frame it.
                        .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                        // HSTS: "only talk to me over HTTPS for a year". Spring only sends it on HTTPS requests.
                        .httpStrictTransportSecurity(hsts -> hsts.includeSubDomains(true)
                                .maxAgeInSeconds(Duration.ofDays(365).toSeconds()))
                        .frameOptions(frame -> frame.deny())
                        .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.NO_REFERRER))
                        .addHeaderWriter(new StaticHeadersWriter("Permissions-Policy",
                                "camera=(), microphone=(), geolocation=()")))
                // X-Content-Type-Options: nosniff and Cache-Control: no-store are on by default.

                // Rate limiting runs after the token was validated, so limits are per user.
                .addFilterAfter(new RateLimitFilter(properties.rateLimit().requestsPerMinute(), auditService),
                        BearerTokenAuthenticationFilter.class);

        return http.build();
    }

    /** Uses our Keycloak role mapping, and the username (not the opaque "sub") as the principal name. */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRealmRoleConverter());
        converter.setPrincipalClaimName("preferred_username");
        return converter;
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(AppSecurityProperties properties) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(properties.allowedOrigins()); // exact origins, never "*"
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setExposedHeaders(List.of("Retry-After"));
        config.setAllowCredentials(false); // no cookies are needed: the token travels in a header
        config.setMaxAge(Duration.ofHours(1));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
