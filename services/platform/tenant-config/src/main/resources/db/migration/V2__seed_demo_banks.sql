-- Fictional demo banks, one per theme. Never use real bank brands in demos.

INSERT INTO tenant (id, display_name, status) VALUES
    ('aurora',   'Aurora Bank',     'ACTIVE'),
    ('meridian', 'Meridian Bank',   'ACTIVE'),
    ('saffron',  'Saffron Finance', 'ACTIVE');

INSERT INTO tenant_branding (tenant_id, theme, primary_color, accent_color, logo_url, points_name) VALUES
    ('aurora',   'CLASSIC', '#1D4ED8', '#F59E0B', '/assets/demo/aurora/logo.svg',   'Aurora Stars'),
    ('meridian', 'PREMIUM', '#0F172A', '#C9A227', '/assets/demo/meridian/logo.svg', 'Meridian Miles'),
    ('saffron',  'VIVID',   '#C2410C', '#15803D', '/assets/demo/saffron/logo.svg',  'Saffron Coins');

INSERT INTO tenant_layout (tenant_id, version, active, note) VALUES
    ('aurora',   1, TRUE, 'Classic preset'),
    ('meridian', 1, TRUE, 'Premium preset'),
    ('saffron',  1, TRUE, 'Vivid preset');

INSERT INTO tenant_layout_widget (tenant_id, version, position, widget) VALUES
    ('aurora', 1, 0, 'GREET'), ('aurora', 1, 1, 'TABS'), ('aurora', 1, 2, 'SEARCH'), ('aurora', 1, 3, 'BALANCE'),
    ('aurora', 1, 4, 'OFFER'), ('aurora', 1, 5, 'TRIPS'), ('aurora', 1, 6, 'TRUST'),
    ('meridian', 1, 0, 'GREET'), ('meridian', 1, 1, 'BALANCE'), ('meridian', 1, 2, 'SEARCH'),
    ('meridian', 1, 3, 'TRIPS'), ('meridian', 1, 4, 'OFFER'), ('meridian', 1, 5, 'TRUST'),
    ('saffron', 1, 0, 'GREET'), ('saffron', 1, 1, 'SEARCH'), ('saffron', 1, 2, 'OFFER'), ('saffron', 1, 3, 'BALANCE'),
    ('saffron', 1, 4, 'TABS'), ('saffron', 1, 5, 'TRIPS'), ('saffron', 1, 6, 'TRUST');
