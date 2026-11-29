-- Orders proposed to couriers, who accept or refuse within a time limit (US6.1, BR17).
CREATE TABLE order_proposals (
    id          BIGSERIAL PRIMARY KEY,
    order_id    BIGINT      NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    courier_id  BIGINT      NOT NULL REFERENCES users (id),
    proposed_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    status      VARCHAR(20) NOT NULL CHECK (status IN ('ACTIVE', 'ACCEPTED', 'REFUSED', 'EXPIRED'))
);

-- One live proposal per order and per courier.
CREATE UNIQUE INDEX uq_proposals_active_order ON order_proposals (order_id) WHERE status = 'ACTIVE';
CREATE UNIQUE INDEX uq_proposals_active_courier ON order_proposals (courier_id) WHERE status = 'ACTIVE';
CREATE INDEX idx_proposals_refused ON order_proposals (order_id, courier_id, status);
