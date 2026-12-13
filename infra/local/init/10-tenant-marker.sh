#!/usr/bin/env bash
# Marks a bank database with the tenant that owns it. Services refuse to use a tenant database
# whose marker does not match the tenant they were configured for.
set -euo pipefail
: "${TP_TENANT_ID:?TP_TENANT_ID must be set for a bank database}"
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" <<SQL
CREATE TABLE IF NOT EXISTS tp_tenant_marker (
  tenant_id  VARCHAR(32) PRIMARY KEY,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
INSERT INTO tp_tenant_marker (tenant_id) VALUES ('${TP_TENANT_ID}') ON CONFLICT DO NOTHING;
SQL
