package com.example.expenseportal.admin;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Talks to the Keycloak Admin REST API. Keycloak is the source of truth for users and roles,
 * so the "manage users" screen changes roles there, and the change shows up in the user's
 * NEXT access token (at most a few minutes later, because JWTs are self-contained).
 */
@Component
public class KeycloakAdminClient {

    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST_OF_MAPS =
            new ParameterizedTypeReference<>() { };
    private static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() { };

    private final RestClient restClient;
    private final KeycloakAdminProperties properties;

    private String cachedToken;
    private Instant cachedTokenExpiry = Instant.EPOCH;

    public KeycloakAdminClient(RestClient.Builder builder, KeycloakAdminProperties properties) {
        this.restClient = builder.baseUrl(properties.serverUrl()).build();
        this.properties = properties;
    }

    public List<Map<String, Object>> listUsers() {
        return get("/admin/realms/{realm}/users?max=200&briefRepresentation=false", LIST_OF_MAPS);
    }

    public List<String> realmRolesOf(String userId) {
        List<Map<String, Object>> roles = get("/admin/realms/{realm}/users/" + userId + "/role-mappings/realm",
                LIST_OF_MAPS);
        return roles.stream().map(role -> String.valueOf(role.get("name"))).toList();
    }

    public Map<String, Object> roleByName(String roleName) {
        return get("/admin/realms/{realm}/roles/" + roleName, MAP);
    }

    public void addRealmRoles(String userId, List<Map<String, Object>> roles) {
        restClient.post().uri("/admin/realms/{realm}/users/{id}/role-mappings/realm", properties.realm(), userId)
                .headers(this::authorize).contentType(MediaType.APPLICATION_JSON).body(roles)
                .retrieve().toBodilessEntity();
    }

    public void removeRealmRoles(String userId, List<Map<String, Object>> roles) {
        restClient.method(org.springframework.http.HttpMethod.DELETE)
                .uri("/admin/realms/{realm}/users/{id}/role-mappings/realm", properties.realm(), userId)
                .headers(this::authorize).contentType(MediaType.APPLICATION_JSON).body(roles)
                .retrieve().toBodilessEntity();
    }

    /** Keycloak's own login events (LOGIN, LOGIN_ERROR, LOGOUT ...). Events are enabled in the realm config. */
    public List<Map<String, Object>> loginEvents(int max) {
        return get("/admin/realms/{realm}/events?type=LOGIN&type=LOGIN_ERROR&type=LOGOUT&type=CODE_TO_TOKEN_ERROR"
                + "&type=REFRESH_TOKEN_ERROR&max=" + max, LIST_OF_MAPS);
    }

    private <T> T get(String uriTemplate, ParameterizedTypeReference<T> type) {
        return restClient.get().uri(uriTemplate, properties.realm()).headers(this::authorize)
                .retrieve().body(type);
    }

    private void authorize(HttpHeaders headers) {
        headers.setBearerAuth(serviceAccountToken());
    }

    /** Client Credentials grant, cached until shortly before it expires. */
    private synchronized String serviceAccountToken() {
        if (cachedToken != null && Instant.now().isBefore(cachedTokenExpiry)) {
            return cachedToken;
        }
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", properties.adminClientId());
        form.add("client_secret", properties.adminClientSecret());

        Map<String, Object> response = restClient.post()
                .uri("/realms/{realm}/protocol/openid-connect/token", properties.realm())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(MAP);
        if (response == null || response.get("access_token") == null) {
            throw new IllegalStateException("Keycloak did not return a service account token");
        }
        long expiresIn = ((Number) response.getOrDefault("expires_in", 60)).longValue();
        cachedToken = (String) response.get("access_token");
        cachedTokenExpiry = Instant.now().plusSeconds(Math.max(5, expiresIn - 30));
        return cachedToken;
    }
}
