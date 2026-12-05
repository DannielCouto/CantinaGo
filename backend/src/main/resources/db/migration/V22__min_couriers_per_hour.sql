-- SCRUM-46 (US5.3): fewer couriers expected than this in an hour is a shortage.
ALTER TABLE order_rules
    ADD COLUMN min_couriers_per_hour INTEGER NOT NULL DEFAULT 2 CHECK (min_couriers_per_hour >= 0);
