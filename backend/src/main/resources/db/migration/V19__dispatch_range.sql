-- SCRUM-49 (US6.3, BR18): battery range of the e-bike and positions of the points of sale.

ALTER TABLE order_rules
    ADD COLUMN km_per_battery_percent NUMERIC(5, 2) NOT NULL DEFAULT 0.50 CHECK (km_per_battery_percent > 0),
    ADD COLUMN range_margin_percent   INTEGER       NOT NULL DEFAULT 20   CHECK (range_margin_percent >= 0);

ALTER TABLE vendors
    ADD COLUMN latitude  DOUBLE PRECISION,
    ADD COLUMN longitude DOUBLE PRECISION;

UPDATE vendors SET latitude = 40.63030, longitude = -8.65950 WHERE name = 'Cantina de Santiago';
UPDATE vendors SET latitude = 40.62370, longitude = -8.65750 WHERE name = 'Cantina do Crasto';
UPDATE vendors SET latitude = 40.63331, longitude = -8.65954 WHERE name = 'Snack-bar do DETI';
UPDATE vendors SET latitude = 40.63110, longitude = -8.65930 WHERE name = 'Bar da Biblioteca';
