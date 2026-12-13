CREATE TABLE srp_policy (
    tenant_id   VARCHAR(32) PRIMARY KEY,
    policy_json TEXT        NOT NULL,
    revision    INTEGER     NOT NULL DEFAULT 1,
    updated_at  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);
