-- Which suppliers each bank may sell. Tenant ids come from the tenant-config service.

CREATE TABLE supplier_enablement (
    tenant_id   VARCHAR(32) NOT NULL,
    supplier_id VARCHAR(40) NOT NULL,
    enabled     BOOLEAN     NOT NULL,
    updated_at  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, supplier_id)
);

-- Demo banks get different supplier mixes, so the same search differs per bank.
INSERT INTO supplier_enablement (tenant_id, supplier_id, enabled) VALUES
    ('aurora',   'mock-skyline', TRUE), ('aurora',   'mock-airhub', TRUE), ('aurora',   'mock-farebox', TRUE),
    ('meridian', 'mock-skyline', TRUE), ('meridian', 'mock-airhub', TRUE), ('meridian', 'mock-farebox', FALSE),
    ('saffron',  'mock-skyline', FALSE), ('saffron', 'mock-airhub', TRUE), ('saffron',  'mock-farebox', TRUE);
