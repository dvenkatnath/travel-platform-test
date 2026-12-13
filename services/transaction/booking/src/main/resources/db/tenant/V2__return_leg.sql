-- Round trips: the return flight is a second leg of the same booking, paid for in one go.
-- The outbound leg keeps the original columns; a one-way booking leaves these empty.
ALTER TABLE bookings ADD COLUMN return_offer_ref      VARCHAR(400);
ALTER TABLE bookings ADD COLUMN return_search_json    TEXT;
ALTER TABLE bookings ADD COLUMN return_expected_sell  NUMERIC(12,2);
ALTER TABLE bookings ADD COLUMN return_supplier_id    VARCHAR(64);
ALTER TABLE bookings ADD COLUMN return_offer_id       VARCHAR(200);
ALTER TABLE bookings ADD COLUMN return_itinerary_json TEXT;
ALTER TABLE bookings ADD COLUMN return_fare_family    VARCHAR(64);
ALTER TABLE bookings ADD COLUMN return_fare_type      VARCHAR(32);
ALTER TABLE bookings ADD COLUMN return_promotion      VARCHAR(120);
ALTER TABLE bookings ADD COLUMN return_sell           NUMERIC(12,2);
ALTER TABLE bookings ADD COLUMN return_net            NUMERIC(12,2);
ALTER TABLE bookings ADD COLUMN return_margin         NUMERIC(12,2);
ALTER TABLE bookings ADD COLUMN return_pnr            VARCHAR(16);
ALTER TABLE bookings ADD COLUMN return_supplier_ref   VARCHAR(80);
