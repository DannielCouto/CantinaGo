-- Preparation, dispatch and delivery of orders (US4.1-US4.3, US6.1, US3.7, US9.1).
ALTER TABLE orders
    ADD COLUMN courier_id    BIGINT REFERENCES users (id),
    ADD COLUMN ready_at      TIMESTAMP WITH TIME ZONE,
    ADD COLUMN assigned_at   TIMESTAMP WITH TIME ZONE,
    ADD COLUMN picked_up_at  TIMESTAMP WITH TIME ZONE,
    ADD COLUMN delivered_at  TIMESTAMP WITH TIME ZONE;

CREATE INDEX idx_orders_courier ON orders (courier_id, status);
