#!/usr/bin/env bash
# Walks through the OAuth 2.0 Authorization Code + PKCE flow from the command line, the same way the
# Angular app does it in the browser, and prints the access token. Use it to call the API with curl:
#
#   TOKEN=$(./scripts/pkce-login.sh alice 'Passw0rd!')
#   curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/expenses/mine
#
# Set VERBOSE=1 to see every step. Requires: bash, curl, openssl, sed, grep.
set -euo pipefail

USERNAME="${1:?usage: pkce-login.sh <username> <password>}"
PASSWORD="${2:?usage: pkce-login.sh <username> <password>}"
KEYCLOAK="${KEYCLOAK_URL:-http://localhost:8180}"
REALM="${REALM:-expense-portal}"
CLIENT_ID="${CLIENT_ID:-expense-portal-spa}"
REDIRECT_URI="${REDIRECT_URI:-http://localhost:4200/}"
OIDC="$KEYCLOAK/realms/$REALM/protocol/openid-connect"

log() { if [[ "${VERBOSE:-0}" == "1" ]]; then echo ">> $*" >&2; fi; }
b64url() { openssl base64 -A | tr '+/' '-_' | tr -d '='; }
urlencode() { local LC_ALL=C s="$1" out="" c i; for ((i = 0; i < ${#s}; i++)); do c="${s:i:1}"
  case "$c" in [a-zA-Z0-9.~_-]) out+="$c" ;; *) out+=$(printf '%%%02X' "'$c") ;; esac; done; echo "$out"; }

JAR=$(mktemp); trap 'rm -f "$JAR"' EXIT

# 1. PKCE: a random secret (code_verifier) and its SHA-256 hash (code_challenge).
VERIFIER=$(openssl rand 48 | b64url)
CHALLENGE=$(printf '%s' "$VERIFIER" | openssl dgst -sha256 -binary | b64url)
STATE=$(openssl rand 16 | b64url)
log "code_verifier=$VERIFIER"
log "code_challenge=$CHALLENGE (only this hash goes to the authorize endpoint)"

# 2. Authorization request: what the browser is redirected to when you click "Log in".
AUTH_URL="$OIDC/auth?response_type=code&client_id=$CLIENT_ID&redirect_uri=$(urlencode "$REDIRECT_URI")&scope=openid%20profile%20email&state=$STATE&code_challenge=$CHALLENGE&code_challenge_method=S256"
log "GET $AUTH_URL"
LOGIN_PAGE=$(curl -s -c "$JAR" -b "$JAR" "$AUTH_URL")
FORM_ACTION=$(printf '%s' "$LOGIN_PAGE" | grep -o 'action="[^"]*"' | head -1 | sed -e 's/^action="//' -e 's/"$//' -e 's/&amp;/\&/g')
[[ -n "$FORM_ACTION" ]] || { echo "Could not find the Keycloak login form. Is Keycloak running at $KEYCLOAK?" >&2; exit 1; }

# 3. The user types the password into KEYCLOAK's page (never into the app). Keycloak answers with a
#    redirect back to the app carrying a short-lived, one-time authorization code.
log "POST credentials to Keycloak's login form"
LOCATION=$(curl -s -o /dev/null -w '%{redirect_url}' -c "$JAR" -b "$JAR" \
  --data-urlencode "username=$USERNAME" --data-urlencode "password=$PASSWORD" "$FORM_ACTION")
CODE=$(printf '%s' "$LOCATION" | sed -n 's/.*[?&]code=\([^&]*\).*/\1/p')
RETURNED_STATE=$(printf '%s' "$LOCATION" | sed -n 's/.*[?&]state=\([^&]*\).*/\1/p')
[[ -n "$CODE" ]] || { echo "Login failed (wrong password, or account temporarily locked by brute-force protection)." >&2; exit 1; }
[[ "$RETURNED_STATE" == "$STATE" ]] || { echo "State mismatch: possible CSRF on the login redirect" >&2; exit 1; }
log "redirected to $LOCATION"

# 4. Token request: exchange the code + the ORIGINAL verifier for tokens. Keycloak hashes the verifier
#    and compares it with the challenge from step 2. A stolen code alone is useless.
log "POST $OIDC/token (grant_type=authorization_code + code_verifier)"
TOKENS=$(curl -s "$OIDC/token" -d grant_type=authorization_code -d client_id="$CLIENT_ID" \
  --data-urlencode "code=$CODE" --data-urlencode "redirect_uri=$REDIRECT_URI" -d code_verifier="$VERIFIER")
ACCESS_TOKEN=$(printf '%s' "$TOKENS" | sed -n 's/.*"access_token":"\([^"]*\)".*/\1/p')
[[ -n "$ACCESS_TOKEN" ]] || { echo "Token exchange failed: $TOKENS" >&2; exit 1; }
log "token response keys: $(printf '%s' "$TOKENS" | grep -o '"[a-z_]*":' | tr -d '":' | tr '\n' ' ')"

echo "$ACCESS_TOKEN"
