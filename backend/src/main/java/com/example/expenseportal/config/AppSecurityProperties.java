package com.example.expenseportal.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Security settings that are read from application.yml / environment variables.
 * Nothing secret is hard-coded in Java code: values come from the environment (12-factor).
 *
 * @param allowedOrigins browser origins allowed to call the API (CORS). Never use "*" together with credentials.
 * @param rateLimit      requests per minute allowed per user (or per IP for anonymous calls)
 */
@ConfigurationProperties(prefix = "app.security")
public record AppSecurityProperties(List<String> allowedOrigins, RateLimit rateLimit) {

    public record RateLimit(int requestsPerMinute) {
    }
}
