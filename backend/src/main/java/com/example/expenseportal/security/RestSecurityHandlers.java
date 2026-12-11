package com.example.expenseportal.security;

import java.io.IOException;

import com.example.expenseportal.audit.AuditAction;
import com.example.expenseportal.audit.AuditService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/**
 * What the API answers when security says "no".
 *
 * <ul>
 *   <li>401 Unauthorized = "I don't know who you are" (no token, expired token, bad signature, wrong audience).</li>
 *   <li>403 Forbidden = "I know who you are, but you may not do this" (missing role, not your expense).</li>
 * </ul>
 * Both are written to the audit log. The body is a small RFC 9457 problem JSON that never leaks
 * internal details such as stack traces or why exactly a token was rejected.
 */
@Component
public class RestSecurityHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final AuditService auditService;
    /** Adds the standard "WWW-Authenticate: Bearer error=..." header that OAuth2 clients expect. */
    private final BearerTokenAuthenticationEntryPoint bearerEntryPoint = new BearerTokenAuthenticationEntryPoint();

    public RestSecurityHandlers(AuditService auditService) {
        this.auditService = auditService;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException exception) throws IOException {
        auditService.record(null, request.getRemoteAddr(), AuditAction.AUTHENTICATION_FAILED,
                request.getMethod() + " " + request.getRequestURI(), exception.getClass().getSimpleName());
        bearerEntryPoint.commence(request, response, exception);
        writeProblem(response, HttpStatus.UNAUTHORIZED, "A valid access token is required.");
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException exception) throws IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String who = auth == null ? null : auth.getName();
        auditService.record(who, request.getRemoteAddr(), AuditAction.ACCESS_DENIED,
                request.getMethod() + " " + request.getRequestURI(), exception.getMessage());
        writeProblem(response, HttpStatus.FORBIDDEN, "You do not have permission to perform this action.");
    }

    private static void writeProblem(HttpServletResponse response, HttpStatus status, String detail)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("""
                {"type":"about:blank","title":"%s","status":%d,"detail":"%s"}"""
                .formatted(status.getReasonPhrase(), status.value(), detail));
    }
}
