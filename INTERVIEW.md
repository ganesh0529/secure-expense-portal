# Interview questions: OAuth 2.0, JWT and Spring Security

25 interview questions with answers based on this project. Each answer begins with a short version you can say in an interview, followed by the details and where to find them in this repo.

**Topics**

* [Section A: OAuth 2.0 and OpenID Connect (1–7)](#section-a-oauth-20-and-openid-connect)
* [Section B: JWT and tokens (8–13)](#section-b-jwt-and-tokens)
* [Section C: Spring Security and @PreAuthorize (14–20)](#section-c-spring-security-and-preauthorize)
* [Section D: Angular and browser security (21–23)](#section-d-angular-and-browser-security)
* [Section E: Design and production (24–25)](#section-e-design-and-production)
* [Quick revision sheet](#quick-revision-sheet)

---

## Section A: OAuth 2.0 and OpenID Connect

### 1. What is the difference between OAuth 2.0 and OpenID Connect?

**Short answer:** OAuth 2.0 handles **authorization**: it gives an app an access token so it can call an API. OpenID Connect (OIDC) is a layer on top of OAuth 2.0 that adds **authentication**. It gives the app an **ID token** that says who the user is.

**Details:**
* OAuth 2.0 alone tells the API "this request is allowed", but it doesn't tell the client app who logged in.
* OIDC adds the `openid` scope, the ID token (always a JWT), the `/userinfo` endpoint and a standard discovery document at `/.well-known/openid-configuration`.
* In this project the Angular app requests `scope: 'openid profile email'`. It gets an ID token for itself and an access token for the API.

**In the repo:** [`auth.config.ts`](frontend/src/app/auth/auth.config.ts)

---

### 2. What are the roles in OAuth 2.0? Map them to this project.

**Short answer:** There are four roles. The **Resource Owner** is the user. The **Client** is the Angular app. The **Authorization Server** is Keycloak. The **Resource Server** is the Spring Boot API.

| Role | In this project | Job |
|---|---|---|
| Resource Owner | Alice, Maria, Adam | Owns the data and logs in |
| Client | Angular SPA (`expense-portal-spa`) | Gets tokens and calls the API |
| Authorization Server | Keycloak | Authenticates users and issues tokens |
| Resource Server | Spring Boot (`expense-api`) | Validates tokens and enforces permissions |

The key point is that **only the Authorization Server ever sees the password**.

---

### 3. Walk me through the Authorization Code flow with PKCE.

**Short answer:** The app redirects the user to Keycloak with a hashed secret (`code_challenge`). The user logs in at Keycloak, and Keycloak redirects back with a one-time `code`. The app then exchanges the code plus the original secret (`code_verifier`) for tokens. Keycloak hashes the verifier and checks that it matches the challenge.

**Steps:**
1. The app creates a random `code_verifier` and computes `code_challenge = BASE64URL(SHA256(code_verifier))`.
2. The browser is redirected to `/auth?response_type=code&client_id=...&redirect_uri=...&state=...&code_challenge=...&code_challenge_method=S256`.
3. The user enters their password on **Keycloak's** login page.
4. Keycloak redirects to `http://localhost:4200/?code=...&state=...`.
5. The app checks that `state` matches, then sends `POST /token` with `code` and `code_verifier`.
6. Keycloak returns the access token, ID token and refresh token.
7. The app calls the API with `Authorization: Bearer <access_token>`.

**In the repo:** [`scripts/pkce-login.sh`](scripts/pkce-login.sh) runs the whole flow with curl. Run it with `VERBOSE=1` to see each step.

---

### 4. Why is PKCE needed? What attack does it prevent?

**Short answer:** It prevents **authorization code interception**. If an attacker steals the code (through a malicious app on the same redirect URI, logs, browser history or a proxy), they still can't exchange it, because they don't have the `code_verifier`. That value never left the real app.

**Details:**
* A SPA is a **public client**, so it can't use a client secret. Anyone can read the JavaScript.
* PKCE acts as a per-login, one-time secret.
* Always use `S256`, not `plain`. This project forces it with the client attribute `pkce.code.challenge.method: S256` in the Keycloak realm.
* OAuth 2.1 makes PKCE mandatory for all clients, including confidential ones.

---

### 5. Why are the Implicit flow and the Password (ROPC) grant not used anymore?

**Short answer:** The **Implicit flow** returns tokens directly in the URL fragment, where browser history, referrer headers and extensions can leak them. It also can't safely use refresh tokens. The **Password grant** makes the app collect the user's password, which defeats the purpose of OAuth and blocks MFA and SSO.

**In the repo:** Both are disabled in [`keycloak/expense-portal-realm.json`](keycloak/expense-portal-realm.json) with `implicitFlowEnabled: false` and `directAccessGrantsEnabled: false`. OAuth 2.1 removes both grants.

---

### 6. What is the Client Credentials grant and where is it used here?

**Short answer:** It's for **machine-to-machine** calls with no user involved. A confidential client authenticates with its own `client_id` and `client_secret` and gets a token for itself.

**In the repo:** The backend uses the `expense-admin-service` client to call the **Keycloak Admin REST API** when an admin changes a user's roles. See [`KeycloakAdminClient.java`](backend/src/main/java/com/example/expenseportal/admin/KeycloakAdminClient.java).

**Follow-up points:**
* The secret comes from an environment variable (`KEYCLOAK_ADMIN_CLIENT_SECRET`) and is never committed.
* The service account follows **least privilege**: it has only `view-users`, `query-users`, `manage-users`, `view-events` and `view-realm`, not `realm-admin`.
* The token is cached until shortly before it expires, so the backend doesn't request a new token on every call.

---

### 7. What are `state` and `nonce`?

**Short answer:** `state` protects the **redirect back to the app** from CSRF. `nonce` protects the **ID token** from replay.

* **state:** A random value the app sends to `/auth` and checks when the user comes back. If it doesn't match, someone may be trying to log the user in to the attacker's account (login CSRF). The app can also carry extra data in it. This project uses it to remember the page the user wanted, like `/approvals`.
* **nonce:** A random value that Keycloak puts inside the ID token. The app checks that it matches the value it sent, so an old or stolen ID token can't be replayed.

**In the repo:** `angular-oauth2-oidc` does both checks. [`pkce-login.sh`](scripts/pkce-login.sh) shows the `state` check explicitly.

---

## Section B: JWT and tokens

### 8. What is a JWT? Is it encrypted?

**Short answer:** A JWT is `header.payload.signature`, with each part base64url-encoded. It is **signed, not encrypted**, so anyone who has the token can read the claims. The signature only proves that the token wasn't changed and who issued it.

* **Header:** `{"alg":"RS256","kid":"..."}` names the algorithm and the key id.
* **Payload:** The claims (`sub`, `exp`, `roles` and so on).
* **Signature:** Keycloak signs `header.payload` with its **private** key. The API verifies the signature with Keycloak's **public** key.

Never put secrets or sensitive personal data in a JWT. If you need confidentiality, use JWE (encrypted JWT), which is rare for access tokens.

**In the repo:** The **Token inspector** page decodes your real tokens.

---

### 9. Access token vs ID token vs refresh token?

| | Access token | ID token | Refresh token |
|---|---|---|---|
| Audience | The API (`aud: expense-api`) | The client app (`aud: expense-portal-spa`) | Keycloak only |
| Purpose | Authorize API calls | Tell the app who logged in | Get new access tokens |
| Lifetime here | 5 minutes | Short | Up to the SSO session (30 min idle) |
| Sent to the API? | Yes | **Never** | **Never** |

**Common mistake:** sending the ID token to an API as a bearer token. Its `aud` is the client, not the API, so a correct API rejects it.

---

### 10. How does the Spring Boot API validate a JWT?

**Short answer:** It checks four things: the **signature** with Keycloak's public keys (JWKS), **`exp`/`nbf`** (the token isn't expired), **`iss`** (the token came from our Keycloak realm) and **`aud`** (the token was meant for `expense-api`).

```yaml
spring.security.oauth2.resourceserver.jwt:
  issuer-uri: http://localhost:8180/realms/expense-portal
  jwk-set-uri: http://keycloak:8080/realms/expense-portal/protocol/openid-connect/certs
  audiences: expense-api
```

**Details:**
* The JWKS is downloaded once and cached. When Keycloak rotates keys, Spring finds the new key by `kid`.
* The API **doesn't call Keycloak for every request**. That's why JWTs scale well, and it's also why they can't be revoked instantly (see Q12).
* `issuer-uri` and `jwk-set-uri` differ in Docker: the browser uses `localhost:8180`, but the backend reaches Keycloak at `keycloak:8080`. Keycloak's `KC_HOSTNAME` pins the `iss` claim to the browser URL.

**In the repo:** [`application.yml`](backend/src/main/resources/application.yml) and [`SecurityConfig.java`](backend/src/main/java/com/example/expenseportal/config/SecurityConfig.java)

---

### 11. Why validate the `aud` (audience) claim?

**Short answer:** It stops **token replay across services**. Without the check, a token that Keycloak issued for some other app in the same realm would also work on your API.

**In the repo:** The Keycloak SPA client has an **audience mapper** that adds `expense-api` to `aud`. The API sets `audiences: expense-api`. Exercise 6 in the README shows that a client-credentials token for the admin service (whose `aud` is `realm-management`) is rejected with 401.

---

### 12. How do you "log out" or revoke a JWT if it's stateless?

**Short answer:** An access token that was already issued **can't be revoked instantly**. It stays valid until `exp`. The practical answer is to keep access tokens **short-lived** and **revoke the refresh token** on logout, so no new access tokens can be issued.

**In this project, logout:**
1. Revokes the refresh token at Keycloak's revocation endpoint (RFC 7009).
2. Ends the Keycloak SSO session with RP-initiated logout (`id_token_hint`).
3. Clears tokens from browser storage.

**When you need instant revocation:** Use **token introspection** (the API asks Keycloak on each call, which is slower), a denylist of `jti` values, or very short token lifetimes.

**Related:** Role changes work the same way. When Adam promotes Bob, Bob only gets the new role in his **next** token (README Exercise 5).

---

### 13. What is refresh token rotation and why does it matter?

**Short answer:** Every time a refresh token is used, Keycloak issues a **new** refresh token and invalidates the old one. If an attacker steals a refresh token and either party uses it after the other already has, Keycloak sees the **reuse** and rejects it.

**In the repo:** The realm sets `revokeRefreshToken: true` and `refreshTokenMaxReuse: 0`. The Angular app refreshes automatically at 75% of the token lifetime (`timeoutFactor: 0.75`, `setupAutomaticSilentRefresh()`), and the **Refresh now** button on the Token inspector shows it happening.

---

## Section C: Spring Security and @PreAuthorize

### 14. How does a request flow through the Spring Security filter chain in this app?

**Short answer:** CORS filter → `BearerTokenAuthenticationFilter` (validates the JWT and builds `JwtAuthenticationToken`) → `RateLimitFilter` → `AuthorizationFilter` (URL rules) → DispatcherServlet → the method security proxy (`@PreAuthorize`) → controller.

**Failures:**
* An invalid or missing token gets **401**, written by our `AuthenticationEntryPoint` with a `WWW-Authenticate: Bearer` header.
* A valid token with the wrong permission gets **403**, written by our `AccessDeniedHandler`.
* Both are recorded in the audit log.

**Tip:** Set `logging.level.org.springframework.security=TRACE` to watch each filter run.

**In the repo:** [`SecurityConfig.java`](backend/src/main/java/com/example/expenseportal/config/SecurityConfig.java) and [`RestSecurityHandlers.java`](backend/src/main/java/com/example/expenseportal/security/RestSecurityHandlers.java)

---

### 15. How do Keycloak roles become Spring authorities?

**Short answer:** Keycloak puts realm roles in a nested claim, `realm_access.roles`. Spring Security's default converter only reads the `scope` claim, so we register a custom `Converter<Jwt, Collection<GrantedAuthority>>` that maps each role to `ROLE_<name>`.

```java
// "realm_access": { "roles": ["USER", "MANAGER"] }  →  ROLE_USER, ROLE_MANAGER
converter.setJwtGrantedAuthoritiesConverter(new KeycloakRealmRoleConverter());
converter.setPrincipalClaimName("preferred_username"); // authentication.getName() = "maria"
```

The converter also **filters** roles to our three app roles, so Keycloak's built-in roles like `offline_access` don't become authorities.

**In the repo:** [`KeycloakRealmRoleConverter.java`](backend/src/main/java/com/example/expenseportal/security/KeycloakRealmRoleConverter.java) and its unit test.

---

### 16. `hasRole` vs `hasAuthority`?

**Short answer:** `hasRole('MANAGER')` checks for the authority `ROLE_MANAGER`, because it adds the `ROLE_` prefix for you. `hasAuthority('ROLE_MANAGER')` needs the full string. Use `hasAuthority` for things that aren't roles, like scopes: `hasAuthority('SCOPE_email')`.

**Common bug:** A converter maps roles **without** the `ROLE_` prefix, and then every `hasRole()` check fails with 403.

---

### 17. How does `@PreAuthorize` work internally? What can you write in it?

**Short answer:** `@EnableMethodSecurity` registers an AOP interceptor. Spring wraps the bean in a **proxy**, and before the method runs, the proxy evaluates the SpEL expression against the current `Authentication`. If the expression is false, it throws `AccessDeniedException`, which becomes a 403.

**What you can use in the expression:**
* **Built-ins:** `hasRole`, `hasAnyRole`, `hasAuthority`, `isAuthenticated()`, `authentication`, `principal`
* **Method arguments:** `#id`, `#request.amount`
* **Spring beans:** `@expenseSecurity.canDecide(#id, authentication)`
* **After the method (`@PostAuthorize` only):** `returnObject`

```java
@PreAuthorize("hasRole('MANAGER') and @expenseSecurity.canDecide(#id, authentication)")
public ExpenseResponse approve(@PathVariable Long id, ...)
```

**Gotchas interviewers like:**
* **Self-invocation:** If a method calls another `@PreAuthorize` method in the **same class**, the check is skipped, because the call doesn't go through the proxy.
* **Private methods** aren't proxied either.
* An annotation at **class level** applies to every method (see `AdminController`).

---

### 18. `@PreAuthorize` vs `@PostAuthorize` vs URL rules in `authorizeHttpRequests`?

| | When it runs | Good for | Example here |
|---|---|---|---|
| `authorizeHttpRequests` | Before the controller, by URL | Coarse rules, deny-by-default | `/api/**` authenticated, everything else `denyAll()` |
| `@PreAuthorize` | Before the method | Roles, rules on arguments | `hasRole('MANAGER') and canDecide(#id)` |
| `@PostAuthorize` | After the method returns | Rules that need the loaded object | `canView(returnObject, authentication)` on `GET /expenses/{id}` |

**Caution with `@PostAuthorize`:** The method has **already run**. Never use it on methods that change data, because the change happens even if access is then denied.

---

### 19. What is IDOR (BOLA) and how does this project prevent it?

**Short answer:** IDOR (Insecure Direct Object Reference), also called BOLA (Broken Object Level Authorization), happens when a user can access another user's object just by changing the id in the URL. It's **#1 in the OWASP API Security Top 10**. A role check alone doesn't stop it, because Bob and Alice both have `ROLE_USER`.

**Fix:** Check **ownership** for every object access:
* `GET /expenses/{id}` has `@PostAuthorize` → `canView()`: owner, a manager of that department, or an admin.
* `DELETE /expenses/{id}` checks `canWithdraw()`: owner, and only while the expense is PENDING.
* The owner is taken from the token's **`sub`** claim. It's **never** read from the request body, and the username isn't used because it can change.

**In the repo:** [`ExpenseSecurity.java`](backend/src/main/java/com/example/expenseportal/expense/ExpenseSecurity.java) and the test `otherUserCannotReadSomeoneElsesExpenseByChangingTheId`.

---

### 20. Why is CSRF protection disabled? Isn't that insecure?

**Short answer:** CSRF attacks rely on the browser **automatically** sending credentials, which means cookies. This API is stateless and only accepts the token in an `Authorization` header, and JavaScript has to add that header on purpose. A malicious site can't make the browser attach it, so CSRF isn't possible here.

**The catch:** If you move to **cookie-based** auth (for example the BFF pattern, or storing the JWT in a cookie), CSRF protection becomes required again, along with `SameSite` cookies.

**In the repo:** The comment in `SecurityConfig` next to `.csrf(csrf -> csrf.disable())`, together with `SessionCreationPolicy.STATELESS`.

---

## Section D: Angular and browser security

### 21. Where should a SPA store tokens? localStorage, sessionStorage, memory or cookies?

**Short answer:** There's no perfect option. It's a trade-off around **XSS**.

| Storage | Pros | Cons |
|---|---|---|
| localStorage | Survives reloads and tabs | Readable by any script (XSS). Lives forever. |
| **sessionStorage** (used here) | Per tab, cleared on close, survives the redirect to Keycloak | Still readable by XSS |
| Memory only | Hardest to steal | Lost on reload. The PKCE verifier can't survive the redirect. |
| HttpOnly cookie (BFF) | JavaScript **can't** read it | Needs a backend-for-frontend and CSRF protection |

**What this project does:** It uses sessionStorage plus a **strict Content Security Policy** (no inline scripts, `script-src 'self'`) so that XSS is much harder.

**What I'd recommend for high-security apps:** The **BFF pattern**, where tokens never reach the browser. It's the direction of the IETF "OAuth for Browser-Based Apps" guidance.

**In the repo:** [`app.config.ts`](frontend/src/app/app.config.ts) and [`frontend/nginx/security-headers.conf`](frontend/nginx/security-headers.conf)

---

### 22. What do the HTTP interceptor and route guards do? Are guards security?

**Short answer:**
* The **interceptor** adds `Authorization: Bearer <token>` to calls to **our API only**, so the token never leaks to third-party URLs. On a 401 it starts a new login.
* **Route guards** (`authGuard`, `roleGuard('MANAGER')`) decide which **pages** to show.

**Guards are UX, not security.** Anyone can change the JavaScript in their browser and open any page. The real protection is `@PreAuthorize` on the API. The same applies to hiding menu items by role.

**In the repo:** [`auth.interceptor.ts`](frontend/src/app/auth/auth.interceptor.ts) and [`auth.guard.ts`](frontend/src/app/auth/auth.guard.ts), with tests in `auth.guard.spec.ts`.

---

### 23. Explain CORS. Is CORS a security feature for the API?

**Short answer:** CORS lets a server tell the **browser** which other origins may read its responses. Before a cross-origin request with an `Authorization` header, the browser sends a **preflight** `OPTIONS` request, and the API answers with `Access-Control-Allow-Origin`, allowed methods and allowed headers.

**Important:** CORS protects **users' browsers**, not the API. curl, Postman or a server ignore CORS completely. Authentication and authorization still have to protect the API.

**In the repo:**
* Origins are an **exact allow-list** from config (`http://localhost:4200`), never `*`.
* Only the needed methods and headers are allowed.
* `allowCredentials(false)`, because no cookies are used.
* A preflight from `https://evil.example` gets 403.

See `corsConfigurationSource()` in `SecurityConfig.java`.

---

## Section E: Design and production

### 24. What other security practices did you implement besides authentication?

**Short answer, as a list:**
1. **Input validation:** Bean Validation (`@NotBlank`, `@DecimalMin`, `@PastOrPresent`) gives a 400 with field errors.
2. **No mass assignment:** Requests are bound to records (DTOs), not JPA entities, so clients can't set `status` or `ownerId`.
3. **SQL injection safety:** Spring Data uses parameterized queries.
4. **Rate limiting:** A Bucket4j token bucket per user or IP returns 429 with `Retry-After`.
5. **Brute-force protection:** Keycloak locks the account after 5 failed logins.
6. **Security headers:** CSP, `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy`, `Permissions-Policy`, and HSTS on HTTPS.
7. **Audit log:** Creations, approvals, role changes, 401/403s and rate-limit hits go to Postgres (`REQUIRES_NEW`, so the audit row survives a rollback). Keycloak login events are shown too.
8. **Safe errors:** RFC 9457 problem JSON with no stack traces.
9. **Least privilege everywhere:** `fullScopeAllowed: false` on clients, a scoped service account, separate database users per service, and non-root containers.
10. **Separation of duties:** Managers can't approve their own expenses.
11. **Secrets in environment variables:** `.env` is git-ignored, and the realm secret is injected at import.
12. **Supply chain:** CodeQL, Trivy, dependency review, gitleaks, `npm audit`, Dependabot, and GitHub Actions pinned to commit SHAs.

---

### 25. What would you change before taking this to production?

**Short answer:**
* **HTTPS everywhere.** Enable HSTS on the frontend and set Keycloak `sslRequired: all`.
* Run Keycloak in **production mode** (`start`, not `start-dev`) with a real hostname, TLS and clustering.
* Turn on **MFA** (OTP or passkeys/WebAuthn) and use a stronger password policy. Remove the demo users.
* Keep secrets in a **secret manager** (Vault, AWS Secrets Manager or Kubernetes secrets) and rotate them.
* Consider the **BFF pattern** so tokens never reach the browser.
* Move **rate limiting** to Redis or the API gateway when running several instances.
* Ship logs and the audit trail to a **SIEM** and alert on spikes in 401s and 403s.
* If instant revocation matters, use shorter token lifetimes or introspection for sensitive endpoints.
* Use **Testcontainers** integration tests against real Keycloak and Postgres in CI.

---

## Quick revision sheet

| Concept | One-line answer |
|---|---|
| OAuth 2.0 | Authorization: get an access token for an API |
| OIDC | Authentication on top of OAuth: adds the ID token |
| PKCE | Hashed one-time secret so a stolen auth code is useless |
| `state` / `nonce` | Stop login CSRF / ID token replay |
| JWT | Signed, not encrypted: header.payload.signature |
| `iss` / `aud` / `exp` | Who issued it / who it's for / when it dies |
| 401 vs 403 | "Who are you?" vs "You may not do this" |
| `hasRole('X')` | Checks authority `ROLE_X` |
| `@PreAuthorize` | SpEL check before the method, through an AOP proxy |
| `@PostAuthorize` | Check after the method using `returnObject`. Never on writes. |
| IDOR / BOLA | Changing an id to reach others' data. Fix with ownership checks. |
| CSRF off | Safe only because tokens travel in headers, not cookies |
| CORS | Browser-side read permission, not API protection |
| Refresh rotation | New refresh token each use. Reuse is detected. |
| Revocation | Short access tokens + revoke the refresh token on logout |
| Route guard | UX only. The API must enforce. |
