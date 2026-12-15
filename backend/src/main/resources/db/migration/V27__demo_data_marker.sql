-- SCRUM-1286 (D4): marks the synthetic history loaded by demo-data/load.sh, so that a re-run can find
-- and replace it without touching what real use created. The application never sets it (FALSE).
ALTER TABLE orders ADD COLUMN demo_data BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE charges ADD COLUMN demo_data BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE rentals ADD COLUMN demo_data BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE tickets ADD COLUMN demo_data BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE payout_runs ADD COLUMN demo_data BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX idx_orders_demo_data ON orders (id) WHERE demo_data;
CREATE INDEX idx_charges_demo_data ON charges (id) WHERE demo_data;
CREATE INDEX idx_rentals_demo_data ON rentals (id) WHERE demo_data;
CREATE INDEX idx_tickets_demo_data ON tickets (id) WHERE demo_data;
CREATE INDEX idx_payout_runs_demo_data ON payout_runs (id) WHERE demo_data;
