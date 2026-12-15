-- Who may use each bank's console, with what rights, and the bank's sign-in policy.
-- Bank staff authenticate at the bank's own workforce IdP; this holds only their work identity
-- (name, work email, title) and the rights the bank's console admins give them.
CREATE TABLE console_user (
    tenant_id       VARCHAR(32)  NOT NULL REFERENCES tenant (id),
    id              VARCHAR(40)  NOT NULL,
    name            VARCHAR(80)  NOT NULL,
    email           VARCHAR(120) NOT NULL,
    title           VARCHAR(80),
    roles           VARCHAR(100) NOT NULL DEFAULT '',
    status          VARCHAR(16)  NOT NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_sign_in_at TIMESTAMP,
    PRIMARY KEY (tenant_id, id),
    CONSTRAINT console_user_email UNIQUE (tenant_id, email)
);

CREATE TABLE console_sign_in_policy (
    tenant_id     VARCHAR(32) PRIMARY KEY REFERENCES tenant (id),
    session_hours INTEGER     NOT NULL DEFAULT 8,
    mfa_required  BOOLEAN     NOT NULL DEFAULT TRUE,
    email_domain  VARCHAR(80)
);

-- Fictional demo staff (same people as the console's demo sign-in), plus one invited and one
-- disabled user so the users page shows every state.
INSERT INTO console_user (tenant_id, id, name, email, title, roles, status) VALUES
    ('aurora',   'priya', 'Priya Menon',   'priya.menon@aurorabank.example',      'Digital products admin', 'BRANDING,RULES,SUPPLIERS,USERS,REPORTS', 'ACTIVE'),
    ('aurora',   'rahul', 'Rahul Iyer',    'rahul.iyer@aurorabank.example',       'Marketing',              'BRANDING',                              'ACTIVE'),
    ('aurora',   'sana',  'Sana Kapadia',  'sana.kapadia@aurorabank.example',     'Partnerships analyst',   'REPORTS',                               'INVITED'),
    ('meridian', 'neha',  'Neha Kapoor',   'neha.kapoor@meridianbank.example',    'Digital products admin', 'BRANDING,RULES,SUPPLIERS,USERS,REPORTS', 'ACTIVE'),
    ('meridian', 'karan', 'Karan Shah',    'karan.shah@meridianbank.example',     'Revenue manager',        'RULES,SUPPLIERS,REPORTS',               'ACTIVE'),
    ('meridian', 'omar',  'Omar Siddiqui', 'omar.siddiqui@meridianbank.example',  'Former marketing lead',  'BRANDING',                              'DISABLED'),
    ('saffron',  'farah', 'Farah Qureshi', 'farah.qureshi@saffronfinance.example', 'Digital products admin', 'BRANDING,RULES,SUPPLIERS,USERS,REPORTS', 'ACTIVE'),
    ('saffron',  'dev',   'Dev Malhotra',  'dev.malhotra@saffronfinance.example',  'Auditor (read only)',    '',                                      'ACTIVE');

INSERT INTO console_sign_in_policy (tenant_id, session_hours, mfa_required, email_domain) VALUES
    ('aurora',   8, TRUE, 'aurorabank.example'),
    ('meridian', 8, TRUE, 'meridianbank.example'),
    ('saffron',  4, TRUE, 'saffronfinance.example');
