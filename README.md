# Secure Expense Portal

A hands-on learning project for **OAuth 2.0 / OpenID Connect, JWTs and role-based security** with:

| Layer | Technology |
|---|---|
| Frontend | Angular 22 + [`angular-oauth2-oidc`](https://github.com/manfredsteyer/angular-oauth2-oidc) |
| Backend | Spring Boot 4.2 (Spring Security 7) as an **OAuth2 Resource Server** |
| Identity provider | [Keycloak](https://www.keycloak.org/) 26 (open source) |
| Database | PostgreSQL 18 + Flyway |
| Runtime | Docker Compose |

> Preparing for interviews? See **[INTERVIEW.md](INTERVIEW.md)**: 25 questions and answers on OAuth 2.0, JWT and Spring Security, all tied to this code.

The app itself is small on purpose: employees submit expenses, managers approve them, admins manage roles and read the audit log. Every feature exists to show one security idea.

| Role | Can do | Main security idea |
|---|---|---|
| `USER` | Submit, list and withdraw **own** expenses | Ownership checks (stops IDOR) |
| `MANAGER` | Approve or reject expenses of **their department**, but never their own | `@PreAuthorize` with a Spring bean, separation of duties |
| `ADMIN` | Change users' roles in Keycloak, read the audit log and login events | Class-level `@PreAuthorize`, Client Credentials grant, auditing |

---

## Contents

1. [Quick start](#1-quick-start)
2. [Architecture](#2-architecture)
3. [The login flow, step by step](#3-the-login-flow-step-by-step)
4. [What's inside a token](#4-whats-inside-a-token)
5. [How `@PreAuthorize` works](#5-how-preauthorize-works)
6. [Security practices in this project](#6-security-practices-in-this-project)
7. [Exercises](#7-exercises)
8. [Before going to production](#8-before-going-to-production)
9. [Project layout](#9-project-layout)
10. [Running without Docker](#10-running-without-docker)
11. [Troubleshooting](#11-troubleshooting)

---

## 1. Quick start

You need Docker with Docker Compose.

```bash
git clone https://github.com/ganesh0529/secure-expense-portal.git
cd secure-expense-portal
cp .env.example .env          # then change the passwords in .env
docker compose up --build
```

The first start takes a few minutes (it builds the backend and frontend images and Keycloak imports the realm). Then open:

| What | URL |
|---|---|
| The app | http://localhost:4200 |
| API | http://localhost:8080/api (health: `/actuator/health`) |
| Keycloak admin console | http://localhost:8180/admin (user and password from `.env`) |

### Demo users

All demo passwords are `Passw0rd!`. They are for local learning only.

| User | Roles | Department | Try this |
|---|---|---|---|
| `alice` | USER | engineering | Submit an expense |
| `bob` | USER | sales | Try to open Alice's expense by its id (you get 403) |
| `maria` | USER, MANAGER | engineering | Approve Alice's expense |
| `sam` | USER, MANAGER | sales | Try to approve an engineering expense (403) |
| `adam` | USER, ADMIN | it | Give Bob the MANAGER role, then read the audit log |

Tip: use a private window per user so their sessions don't mix.

---

## 2. Architecture

```mermaid
flowchart LR
    Browser["Browser<br/>Angular SPA<br/>:4200"]
    KC["Keycloak<br/>:8180<br/>(Authorization Server)"]
    API["Spring Boot API<br/>:8080<br/>(Resource Server)"]
    DB[("Postgres<br/>expenses DB")]
    KCDB[("Postgres<br/>keycloak DB")]

    Browser -- "1 login redirect + PKCE<br/>4 token refresh, logout" --> KC
    Browser -- "5 REST calls with<br/>Authorization: Bearer JWT" --> API
    API -- "fetch public signing keys (JWKS)<br/>Admin API (client credentials)" --> KC
    API --> DB
    KC --> KCDB
```

OAuth 2.0 names for the three parties:

* **Authorization Server** (Keycloak): logs users in and issues tokens. It's the only place that ever sees passwords.
* **Client** (the Angular app): gets tokens for the user and sends them to the API. It's a *public* client because code in a browser can't keep a secret.
* **Resource Server** (the Spring Boot API): accepts requests only with a valid access token, and decides what each user may do.

---

## 3. The login flow, step by step

This is the **Authorization Code flow with PKCE**, the current best practice for single-page apps (OAuth 2.1 and the [OAuth for Browser-Based Apps](https://datatracker.ietf.org/doc/draft-ietf-oauth-browser-based-apps/) guidance). The implicit flow and the password grant are disabled in Keycloak.

```mermaid
sequenceDiagram
    autonumber
    actor U as User
    participant A as Angular app
    participant K as Keycloak
    participant S as Spring Boot API

    U->>A: Click "Log in"
    A->>A: Create code_verifier (random) and code_challenge = SHA256(verifier)
    A->>K: Redirect to /auth?response_type=code&client_id&redirect_uri&state&code_challenge
    K->>U: Login page (Keycloak's, not the app's)
    U->>K: Username + password
    K->>A: Redirect back to http://localhost:4200/?code=...&state=...
    A->>A: Check state matches (stops login CSRF)
    A->>K: POST /token: code + code_verifier
    K->>K: SHA256(code_verifier) == code_challenge?
    K->>A: access_token, id_token, refresh_token
    A->>S: GET /api/expenses/mine with Authorization: Bearer access_token
    S->>S: Verify signature (JWKS), exp, iss, aud. Map roles. Check @PreAuthorize.
    S->>A: 200 OK (or 401 / 403)
    Note over A,K: At 75% of the token lifetime the app sends the refresh_token<br/>to /token and gets a new pair (refresh tokens rotate)
```

Each step has a matching comment in the code, marked **STEP n**:

| Step | Where | What happens |
|---|---|---|
| 1 | [`auth.config.ts`](frontend/src/app/auth/auth.config.ts) | OIDC settings: issuer, client id, `responseType: 'code'` (PKCE is automatic) |
| 2 | [`auth.service.ts`](frontend/src/app/auth/auth.service.ts) `init()` | Load discovery document, exchange `?code=` for tokens, start auto refresh |
| 2b | [`auth.interceptor.ts`](frontend/src/app/auth/auth.interceptor.ts) | Adds `Authorization: Bearer ...` to **API calls only** |
| 3 | [`SecurityConfig.java`](backend/src/main/java/com/example/expenseportal/config/SecurityConfig.java) | `oauth2ResourceServer().jwt()` validates the token |
| 4 | [`KeycloakRealmRoleConverter.java`](backend/src/main/java/com/example/expenseportal/security/KeycloakRealmRoleConverter.java) | `realm_access.roles` becomes `ROLE_USER`, `ROLE_MANAGER` ... |
| 5 | [`ExpenseController.java`](backend/src/main/java/com/example/expenseportal/expense/ExpenseController.java) | `@PreAuthorize` / `@PostAuthorize` on each endpoint |

### See it from the command line

[`scripts/pkce-login.sh`](scripts/pkce-login.sh) performs the same flow with `curl` and `openssl`, printing every step:

```bash
VERBOSE=1 ./scripts/pkce-login.sh alice 'Passw0rd!'

TOKEN=$(./scripts/pkce-login.sh alice 'Passw0rd!')
curl -i -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/expenses/mine     # 200
curl -i -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/admin/users       # 403
curl -i http://localhost:8080/api/expenses/mine                                       # 401
```

### Logout

"Log out" calls `revokeTokenAndLogout()`: it revokes the refresh token at Keycloak's revocation endpoint and then redirects to Keycloak's end-session endpoint (RP-initiated logout) so the Keycloak SSO session ends too. Without the second part, clicking "Log in" again would log you straight back in without a password.

**Important:** an access token that was already issued stays valid until it expires (5 minutes here), even after logout. That's the price of self-contained JWTs, and the reason access tokens should be short-lived.

---

## 4. What's inside a token

Log in and open **Token inspector** in the app to see your real tokens. A trimmed access token for `maria`:

```jsonc
{
  "iss": "http://localhost:8180/realms/expense-portal", // who issued it, checked by the API
  "aud": "expense-api",                                 // who it is FOR, checked by the API
  "azp": "expense-portal-spa",                          // which client asked for it
  "sub": "62bb69b0-...",                                // stable user id: use this as the owner key
  "exp": 1797011972, "iat": 1797011672,                 // 5 minute lifetime
  "realm_access": { "roles": ["USER", "MANAGER"] },     // our app roles
  "department": "engineering",                          // custom claim from a Keycloak mapper
  "preferred_username": "maria",
  "scope": "openid email profile"
}
```

| Token | Who reads it | Purpose |
|---|---|---|
| **Access token** (JWT) | The API | "This request is allowed on behalf of user X with roles Y". Short-lived. |
| **ID token** (JWT) | The Angular app only | "User X logged in at time T". Never send it to an API as a credential. |
| **Refresh token** | Keycloak only | Gets new access tokens without asking for the password again. Rotated on every use; an old one is rejected. |

Things worth noticing:

* A JWT is **signed, not encrypted**. Anyone holding it can read it (paste one into [jwt.io](https://jwt.io) if you like, but only demo tokens). Never put secrets in claims.
* Decoding in the frontend is fine for showing the UI, but only the backend's **signature check** makes a claim trustworthy.
* The `aud` claim comes from an audience mapper on the `expense-portal-spa` client. The API rejects tokens whose `aud` doesn't include `expense-api` (`spring.security.oauth2.resourceserver.jwt.audiences`).
* `department` comes from a user attribute. Users can **see** but not **edit** it (Keycloak user profile permissions), otherwise they could move themselves into another manager's team.
* The SPA client has `fullScopeAllowed: false` plus explicit scope mappings, so tokens only carry `USER`, `MANAGER` and `ADMIN`, not every role in the realm.

---

## 5. How `@PreAuthorize` works

`@EnableMethodSecurity` (in `SecurityConfig`) wraps your beans in a proxy. Before a method runs, the proxy evaluates the SpEL expression in `@PreAuthorize`. If it's false, it throws `AccessDeniedException`, which Spring Security turns into **403**. With `@PostAuthorize`, the method runs first and the expression can look at `returnObject`.

```java
@PostMapping("/{id}/approve")
@PreAuthorize("hasRole('MANAGER') and @expenseSecurity.canDecide(#id, authentication)")
public ExpenseResponse approve(@PathVariable Long id, ...) { ... }
```

* `hasRole('MANAGER')` checks for the authority `ROLE_MANAGER` (the `ROLE_` prefix is added for you). The authority came from the JWT via `KeycloakRealmRoleConverter`.
* `@expenseSecurity` is the Spring bean named `expenseSecurity` ([`ExpenseSecurity.java`](backend/src/main/java/com/example/expenseportal/expense/ExpenseSecurity.java)).
* `#id` is the method parameter `id`, and `authentication` is the current `JwtAuthenticationToken`.

### Endpoint rules

| Endpoint | Rule | Kind of check |
|---|---|---|
| `POST /api/expenses` | `hasRole('USER')` | Role (RBAC) |
| `GET /api/expenses/mine` | `hasRole('USER')` | Role; the query filters by the token's `sub` |
| `GET /api/expenses/{id}` | `@PostAuthorize("@expenseSecurity.canView(returnObject, authentication)")` | Owner, a manager of that department, or an admin |
| `DELETE /api/expenses/{id}` | `hasRole('USER') and @expenseSecurity.canWithdraw(#id, authentication)` | Ownership + state |
| `GET /api/expenses/team/pending` | `hasRole('MANAGER')` | Role; query filters by department and excludes own |
| `POST /api/expenses/{id}/approve` and `/reject` | `hasRole('MANAGER') and @expenseSecurity.canDecide(#id, authentication)` | Role + same department + not your own |
| `GET /api/expenses` | `hasRole('ADMIN')` | Role |
| `/api/admin/**` | `@PreAuthorize("hasRole('ADMIN')")` on the class | Applies to every method |
| `GET /api/me` | `isAuthenticated()` | Shows what the backend sees in your token |

### Why roles are not enough

Every employee has `ROLE_USER`. If `GET /api/expenses/{id}` only checked `hasRole('USER')`, Bob could read Alice's expense by changing the number in the URL. That's **IDOR / Broken Object Level Authorization**, number 1 in the [OWASP API Security Top 10](https://owasp.org/API-Security/editions/2023/en/0xa1-broken-object-level-authorization/). The `ExpenseSecurity` checks fix that.

### Tests you can read like a spec

[`ExpenseControllerSecurityTest.java`](backend/src/test/java/com/example/expenseportal/expense/ExpenseControllerSecurityTest.java) uses Spring Security's `jwt()` test helper to send fake, already-validated tokens and asserts 200 / 401 / 403 for each rule, for example `otherUserCannotReadSomeoneElsesExpenseByChangingTheId` and `managerCannotApproveOwnExpense`. Run them with `cd backend && mvn test`.

### A note on `FACTOR_BEARER`

On `/api/me` you'll see an authority `FACTOR_BEARER` next to your roles. Spring Security 7 adds a "factor" authority for each way you authenticated, which makes rules like "this needs a bearer token *and* a second factor" possible. You can ignore it here.

---

## 6. Security practices in this project

| Practice | Where | Why |
|---|---|---|
| Authorization Code + **PKCE**, no implicit / password grant | Keycloak realm, `auth.config.ts` | Stolen codes are useless; the app never sees passwords |
| `state` and `nonce` checks | `angular-oauth2-oidc` | Stop login CSRF and ID token replay |
| Short access tokens (5 min), **rotating refresh tokens** | Realm: `accessTokenLifespan`, `revokeRefreshToken` | Limits damage of a leaked token; reuse of an old refresh token is detected |
| Logout revokes refresh token **and** ends SSO session | `auth.service.ts` `logout()` | Real logout, not just "forget tokens locally" |
| JWT validation: signature, `exp`, `iss`, **`aud`** | `application.yml`, `SecurityConfig` | A token for another app can't be replayed here |
| Deny by default | `anyRequest().denyAll()` | Forgotten endpoints are closed, not open |
| Role checks + **object-level** checks | `@PreAuthorize`, `ExpenseSecurity` | RBAC alone doesn't stop IDOR |
| Separation of duties | `canDecide()` | Managers can't approve their own expenses |
| Least privilege in Keycloak | `fullScopeAllowed: false`, scoped service account | Tokens and the backend get only the roles they need |
| Admin guard rail | `AdminService.updateRoles()` | An admin can't remove their own ADMIN role |
| Stateless API, CSRF reasoning | `SecurityConfig` comments | Bearer tokens in headers aren't sent automatically, so CSRF doesn't apply; cookies would need CSRF protection |
| Strict **CORS** allow-list | `corsConfigurationSource()` | Only `http://localhost:4200` may call the API from a browser |
| Security headers on API | `SecurityConfig.headers()` | CSP, `X-Frame-Options`, `nosniff`, `Referrer-Policy`, `Permissions-Policy`, HSTS on HTTPS |
| Strict **CSP** on the SPA | [`frontend/nginx/security-headers.conf`](frontend/nginx/security-headers.conf) | Main defense against XSS stealing tokens; no inline scripts allowed |
| Token sent only to our API | `auth.interceptor.ts` | Never leak tokens to third-party URLs |
| Input validation | `@Valid` + Bean Validation in `ExpenseDtos`, Angular validators | Bad input is rejected with 400 before business logic |
| No mass assignment | Request records instead of entities | Clients can't set `status` or `ownerId` |
| SQL injection safe | Spring Data JPA derived queries | Values are always bound parameters |
| Optimistic locking | `@Version` on `Expense` | Two managers can't overwrite each other's decision |
| **Rate limiting** (token bucket) | [`RateLimitFilter.java`](backend/src/main/java/com/example/expenseportal/ratelimit/RateLimitFilter.java) | 429 + `Retry-After` per user / IP |
| Brute-force protection | Realm `bruteForceProtected` | Account temporarily locked after 5 wrong passwords |
| **Audit log** | `AuditService`, `audit_event` table; Keycloak events | Who did what and when, including 401/403s and logins |
| Safe error responses | `GlobalExceptionHandler`, `server.error.*` | RFC 9457 problem JSON, no stack traces |
| Minimal actuator | `management.endpoints.web.exposure.include: health` | No `/env`, `/heapdump` leaks |
| **Secrets in environment variables** | `.env` (git-ignored), `${...}` in `application.yml` and the realm file | Nothing secret in git |
| Separate DB users per service | [`postgres/init-databases.sh`](postgres/init-databases.sh) | The app can't read Keycloak's password hashes |
| Non-root containers, small images | Both `Dockerfile`s | Smaller attack surface |
| Postgres bound to `127.0.0.1` | `docker-compose.yml` | Not reachable from your network |
| **Dependency scanning**, SAST, secret scanning | [`.github/workflows/security.yml`](.github/workflows/security.yml): CodeQL, Trivy, dependency review, gitleaks, `npm audit` | Find vulnerable libraries and leaked secrets in CI |
| Automated updates | [`.github/dependabot.yml`](.github/dependabot.yml) | Security fixes arrive as pull requests |
| Actions pinned to commit SHAs, read-only `GITHUB_TOKEN` | Workflows | Protects CI from a hijacked action tag |

---

## 7. Exercises

Try these in order. Each one shows a concept from the outside.

1. **Read your token.** Log in as `maria`, open Token inspector, find `realm_access.roles`, `aud`, `department` and `exp`. Click "Ask the API who I am" and compare.
2. **401 vs 403.** In the API playground, send each call as `alice`, then as `maria`, then as `adam`. When do you get 401, and when 403?
3. **IDOR.** As `alice`, submit an expense and note its id. Log in as `bob` and request `GET /expenses/{id}` with that id in the playground. Then read `ExpenseSecurity.canView()`.
4. **Separation of duties.** Make `maria` submit an expense, then try to approve it as `maria` using the playground's approve call. Which line in `canDecide()` stops it?
5. **Tokens are snapshots.** As `adam`, give `bob` the MANAGER role. In bob's existing session, open Approvals: still 403. Click "Refresh now" in Token inspector (or log in again) and try again. Why?
6. **Tamper with a token.** Get a token with `scripts/pkce-login.sh`, change one character in the payload part and call the API. Then try a token from the `expense-admin-service` client (client credentials) against the API: the `aud` check rejects it.
7. **Rate limit.** Run `for i in $(seq 70); do curl -s -o /dev/null -w '%{http_code} ' -H "Authorization: Bearer $TOKEN" localhost:8080/api/expenses/mine; done` and watch the 429s appear. Then find them in the audit log.
8. **Brute force.** Log in with a wrong password 5 times. Watch the `LOGIN_ERROR` events in the audit page, then check the user in the Keycloak admin console.
9. **Watch the filter chain.** Set `logging.level.org.springframework.security=TRACE` in `application.yml` and follow one request through `BearerTokenAuthenticationFilter`, `AuthorizationFilter` and the method security interceptor.
10. **Write a rule.** Add "managers can only approve up to 5,000; larger amounts need ADMIN" with `@PreAuthorize`, and a test in `ExpenseControllerSecurityTest` for it.

---

## 8. Before going to production

This repo is tuned for learning on `localhost`. For a real deployment:

* **HTTPS everywhere**, then enable HSTS on the frontend (commented in the nginx config) and set Keycloak `sslRequired` to `all`.
* Run Keycloak with `start` (not `start-dev`), a real hostname, TLS and its own production settings.
* Remove the demo users and passwords. Use a stronger password policy, and turn on MFA (Keycloak supports OTP and passkeys/WebAuthn).
* Keep secrets in a secret manager, not a `.env` file. Rotate the admin client secret.
* Consider the **Backend-for-Frontend (BFF)** pattern: the browser holds only an `HttpOnly`, `Secure`, `SameSite` session cookie and a small server keeps the tokens. It removes token theft by XSS, which is why it's the recommendation for high-security SPAs. (With cookies you then need CSRF protection again.)
* Move rate limiting to a shared store (Redis) or the API gateway when you run more than one instance.
* Ship logs and the audit trail to a central, append-only system (SIEM).

---

## 9. Project layout

```
.
├── docker-compose.yml           # Postgres, Keycloak, backend, frontend
├── .env.example                 # copy to .env; all secrets live there
├── keycloak/expense-portal-realm.json   # realm, roles, clients, mappers, demo users
├── postgres/init-databases.sh   # one DB + user per service
├── scripts/pkce-login.sh        # Authorization Code + PKCE with curl
├── backend/                     # Spring Boot API
│   └── src/main/java/com/example/expenseportal/
│       ├── config/SecurityConfig.java        # filter chain, JWT, CORS, headers
│       ├── security/                         # role converter, 401/403 handlers
│       ├── expense/                          # controller (@PreAuthorize), service, ExpenseSecurity
│       ├── admin/                            # Keycloak Admin API client, user/role management
│       ├── audit/                            # audit log
│       ├── ratelimit/RateLimitFilter.java    # Bucket4j token bucket
│       └── me/MeController.java              # "what does the backend see?"
├── frontend/                    # Angular app
│   ├── nginx/                   # production web server config + security headers
│   └── src/app/
│       ├── auth/                # config, service, interceptor, guards
│       ├── api/                 # typed API client
│       └── pages/               # home, token inspector, expenses, approvals, admin
└── .github/                     # CI, security scans, Dependabot
```

---

## 10. Running without Docker

Useful while you change code, since both apps reload quickly.

```bash
# 1. Postgres and Keycloak still run in Docker
docker compose up postgres keycloak

# 2. Backend (Java 21+), in another terminal
cd backend
DB_PASSWORD=<APP_DB_PASSWORD from .env> \
KEYCLOAK_ADMIN_CLIENT_SECRET=<KC_ADMIN_SERVICE_SECRET from .env> \
mvn spring-boot:run

# 3. Frontend (Node 22+), in another terminal
cd frontend
npm install
npm start          # http://localhost:4200
```

Tests: `cd backend && mvn test` and `cd frontend && npx ng test --watch=false`.

---

## 11. Troubleshooting

| Symptom | Likely cause |
|---|---|
| `init-databases.sh: /bin/bash^M: bad interpreter`, then Keycloak fails with `role "keycloak" does not exist` | Windows line endings (CRLF) in the shell script. The repo's `.gitattributes` now forces LF. Re-checkout the files (`git rm --cached -r -q . && git reset --hard`), then `docker compose down -v` and `docker compose up --build`. |
| Login page says "Invalid parameter: redirect_uri" | The app isn't on `http://localhost:4200`. Keycloak only accepts registered redirect URIs. |
| Every API call is 401 | Token `iss` doesn't match `KEYCLOAK_ISSUER_URI`, or `aud` lacks `expense-api`. Check `/api/me` with `curl` and the backend log. |
| Admin pages show "identity provider could not be reached" | `KEYCLOAK_ADMIN_CLIENT_SECRET` in the backend differs from `KC_ADMIN_SERVICE_SECRET` used at realm import. |
| Postgres init script didn't run after a fix | It only runs on an empty volume. `docker compose down -v` deletes the volume so it runs again. |
| I changed the realm file but nothing changed | Keycloak imports a realm only if it doesn't exist yet. Run `docker compose down -v` (deletes all data) and start again. |
| CORS error in the browser console | The page's origin isn't in `CORS_ALLOWED_ORIGINS`. |
| A role change doesn't apply | The user's current access token was issued before the change. Wait up to 5 minutes or log in again. |
