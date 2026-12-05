-- Problems customers report on delivered orders, refunded in part by the assistance (SCRUM-61).
ALTER TABLE charges DROP CONSTRAINT charges_type_check;
ALTER TABLE charges ADD CONSTRAINT charges_type_check
    CHECK (type IN ('DEPOSIT', 'DEPOSIT_REFUND', 'OVERTIME', 'ORDER', 'TIP', 'REFUND', 'PARTIAL_REFUND'));

CREATE TABLE problem_reports (
    id               BIGSERIAL PRIMARY KEY,
    order_id         BIGINT        NOT NULL UNIQUE REFERENCES orders (id),
    customer_id      BIGINT        NOT NULL REFERENCES users (id),
    description      VARCHAR(500)  NOT NULL,
    photo            BYTEA,
    photo_type       VARCHAR(20) CHECK (photo_type IN ('image/jpeg', 'image/png', 'image/webp')),
    refund_amount    NUMERIC(8, 2) NOT NULL CHECK (refund_amount > 0),
    status           VARCHAR(20)   NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    reported_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    decided_by       BIGINT REFERENCES users (id),
    decided_at       TIMESTAMP WITH TIME ZONE,
    rejection_reason VARCHAR(300)
);

CREATE INDEX idx_problem_reports_status ON problem_reports (status, reported_at);

CREATE TABLE problem_report_lines (
    report_id    BIGINT        NOT NULL REFERENCES problem_reports (id) ON DELETE CASCADE,
    position     INT           NOT NULL,
    product_id   BIGINT        NOT NULL REFERENCES products (id),
    product_name VARCHAR(100)  NOT NULL,
    quantity     INT           NOT NULL CHECK (quantity > 0),
    amount       NUMERIC(8, 2) NOT NULL CHECK (amount >= 0),
    PRIMARY KEY (report_id, position)
);
