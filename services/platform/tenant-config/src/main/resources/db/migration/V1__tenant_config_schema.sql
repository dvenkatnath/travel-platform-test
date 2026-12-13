-- Control-plane schema for tenant configuration. Non-personal data only.

CREATE TABLE tenant (
    id           VARCHAR(32)  PRIMARY KEY,
    display_name VARCHAR(100) NOT NULL,
    status       VARCHAR(16)  NOT NULL,
    created_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE tenant_branding (
    tenant_id     VARCHAR(32)  PRIMARY KEY REFERENCES tenant (id),
    theme         VARCHAR(16)  NOT NULL,
    primary_color CHAR(7)      NOT NULL,
    accent_color  CHAR(7)      NOT NULL,
    logo_url      VARCHAR(500),
    heading_font  VARCHAR(60),
    body_font     VARCHAR(60),
    points_name   VARCHAR(40)  NOT NULL,
    revision      INTEGER      NOT NULL DEFAULT 1,
    updated_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE tenant_layout (
    tenant_id  VARCHAR(32)  NOT NULL REFERENCES tenant (id),
    version    INTEGER      NOT NULL,
    active     BOOLEAN      NOT NULL DEFAULT FALSE,
    note       VARCHAR(200),
    created_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, version)
);

CREATE TABLE tenant_layout_widget (
    tenant_id VARCHAR(32) NOT NULL,
    version   INTEGER     NOT NULL,
    position  INTEGER     NOT NULL,
    widget    VARCHAR(32) NOT NULL,
    PRIMARY KEY (tenant_id, version, position),
    FOREIGN KEY (tenant_id, version) REFERENCES tenant_layout (tenant_id, version)
);
