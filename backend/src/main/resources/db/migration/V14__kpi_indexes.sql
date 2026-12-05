-- US11.1 and US11.3: the manager's indicators read a month of orders, uses and tickets by date.
-- Without these, each KPI query scans the whole table. V13 is taken by the courier applications.
CREATE INDEX idx_orders_delivered_at ON orders (delivered_at) WHERE delivered_at IS NOT NULL;
CREATE INDEX idx_orders_created_at ON orders (created_at);
CREATE INDEX idx_rentals_started_at ON rentals (started_at);
CREATE INDEX idx_tickets_closed_at ON tickets (closed_at) WHERE closed_at IS NOT NULL;
