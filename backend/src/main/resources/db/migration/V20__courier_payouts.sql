-- SCRUM-59 (US9.3, BR14): courier payouts per week or month; each delivery remembers the payout that paid it.

CREATE TABLE payout_runs (
    id           BIGSERIAL PRIMARY KEY,
    period_kind  VARCHAR(5)  NOT NULL CHECK (period_kind IN ('WEEK', 'MONTH')),
    period_start DATE        NOT NULL,
    period_end   DATE        NOT NULL CHECK (period_end >= period_start),
    generated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    generated_by BIGINT      NOT NULL REFERENCES users (id),
    CONSTRAINT uq_payout_runs_period UNIQUE (period_kind, period_start)
);

CREATE TABLE courier_payouts (
    id         BIGSERIAL PRIMARY KEY,
    run_id     BIGINT        NOT NULL REFERENCES payout_runs (id) ON DELETE CASCADE,
    courier_id BIGINT        NOT NULL REFERENCES users (id),
    deliveries INT           NOT NULL CHECK (deliveries > 0),
    fees       NUMERIC(10, 2) NOT NULL CHECK (fees >= 0),
    tips       NUMERIC(10, 2) NOT NULL CHECK (tips >= 0),
    total      NUMERIC(10, 2) NOT NULL CHECK (total >= 0),
    CONSTRAINT uq_courier_payouts_run_courier UNIQUE (run_id, courier_id)
);

CREATE INDEX idx_courier_payouts_courier ON courier_payouts (courier_id);

ALTER TABLE orders ADD COLUMN payout_id BIGINT REFERENCES courier_payouts (id);
CREATE INDEX idx_orders_unpaid_delivered ON orders (delivered_at) WHERE status = 'DELIVERED' AND payout_id IS NULL;
