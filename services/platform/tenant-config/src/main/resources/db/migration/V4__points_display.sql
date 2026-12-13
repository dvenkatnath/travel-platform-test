-- How fares present the bank's points: money off the fare, or points earned on the booking.
-- The rupee value of a point stays with the bank's loyalty system.
ALTER TABLE tenant_branding ADD COLUMN points_display VARCHAR(16) NOT NULL DEFAULT 'OFF_FARE';
ALTER TABLE tenant_branding ADD COLUMN earn_percent NUMERIC(5,2) NOT NULL DEFAULT 2.00;

-- Demo banks: Meridian shows points earned so the demo can show both styles side by side.
UPDATE tenant_branding SET points_display = 'EARN', earn_percent = 3.00, revision = revision + 1,
    updated_at = CURRENT_TIMESTAMP WHERE tenant_id = 'meridian';
