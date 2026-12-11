package com.example.expenseportal.admin;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Credentials of the "expense-admin-service" client. It uses the OAuth2 Client Credentials grant:
 * a machine logs in as itself (no user involved) to call the Keycloak Admin REST API.
 * The secret comes from an environment variable, never from source code.
 */
@ConfigurationProperties(prefix = "app.keycloak")
public record KeycloakAdminProperties(String serverUrl, String realm, String adminClientId, String adminClientSecret) {
}
