#!/bin/bash
# Runs once, on the first start of an empty Postgres volume.
# Creates one database and one user per service, so the app user can't read Keycloak's tables
# (password hashes, sessions ...) and vice versa. That's least privilege at the database level.
set -euo pipefail

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres \
  -v app_pw="$APP_DB_PASSWORD" -v kc_pw="$KEYCLOAK_DB_PASSWORD" <<'SQL'
CREATE ROLE expense_app LOGIN PASSWORD :'app_pw';
CREATE DATABASE expenses OWNER expense_app;
REVOKE ALL ON DATABASE expenses FROM PUBLIC;

CREATE ROLE keycloak LOGIN PASSWORD :'kc_pw';
CREATE DATABASE keycloak OWNER keycloak;
REVOKE ALL ON DATABASE keycloak FROM PUBLIC;
SQL
