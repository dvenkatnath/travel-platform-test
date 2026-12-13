-- Align the demo banks with the approved UI/UX designs (2026-12-13):
-- Aurora on Premium, Meridian on Classic, Saffron on Vivid, with the designed colours,
-- points names and preset home layouts. Old layouts stay as version 1 for rollback.

UPDATE tenant_branding SET theme = 'PREMIUM', primary_color = '#1E3A8A', accent_color = '#D4B57A',
    points_name = 'Aurora Points', revision = revision + 1, updated_at = CURRENT_TIMESTAMP WHERE tenant_id = 'aurora';
UPDATE tenant_branding SET theme = 'CLASSIC', primary_color = '#0F6B53', accent_color = '#7FD1B0',
    points_name = 'Meridian Miles', revision = revision + 1, updated_at = CURRENT_TIMESTAMP WHERE tenant_id = 'meridian';
UPDATE tenant_branding SET theme = 'VIVID', primary_color = '#B4441C', accent_color = '#F2A65A',
    points_name = 'Saffron Coins', revision = revision + 1, updated_at = CURRENT_TIMESTAMP WHERE tenant_id = 'saffron';

UPDATE tenant_layout SET active = FALSE WHERE tenant_id IN ('aurora', 'meridian', 'saffron');

INSERT INTO tenant_layout (tenant_id, version, active, note) VALUES
    ('aurora',   2, TRUE, 'Premium preset'),
    ('meridian', 2, TRUE, 'Classic preset'),
    ('saffron',  2, TRUE, 'Vivid preset');

INSERT INTO tenant_layout_widget (tenant_id, version, position, widget) VALUES
    ('aurora', 2, 0, 'GREET'), ('aurora', 2, 1, 'SEARCH'), ('aurora', 2, 2, 'BALANCE'), ('aurora', 2, 3, 'TRUST'), ('aurora', 2, 4, 'OFFER'),
    ('meridian', 2, 0, 'TABS'), ('meridian', 2, 1, 'SEARCH'), ('meridian', 2, 2, 'BALANCE'), ('meridian', 2, 3, 'OFFER'), ('meridian', 2, 4, 'TRIPS'),
    ('saffron', 2, 0, 'GREET'), ('saffron', 2, 1, 'TABS'), ('saffron', 2, 2, 'SEARCH'), ('saffron', 2, 3, 'OFFER'), ('saffron', 2, 4, 'TRIPS');
