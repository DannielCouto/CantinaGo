-- Charges through the payment gateway (BR4 deposit, BR5 overtime; orders later).
CREATE TABLE charges (
    id             BIGSERIAL PRIMARY KEY,
    type           VARCHAR(20)   NOT NULL
        CHECK (type IN ('DEPOSIT', 'DEPOSIT_REFUND', 'OVERTIME', 'ORDER', 'TIP', 'REFUND')),
    amount         NUMERIC(8, 2) NOT NULL CHECK (amount >= 0),
    status         VARCHAR(20)   NOT NULL CHECK (status IN ('ACCEPTED', 'DECLINED')),
    gateway_ref    VARCHAR(100),
    decline_reason VARCHAR(200),
    rental_id      BIGINT REFERENCES rentals (id),
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_charges_rental ON charges (rental_id);
-- A rental has at most one deposit, one deposit refund and one overtime charge.
CREATE UNIQUE INDEX uq_charges_rental_type ON charges (rental_id, type) WHERE rental_id IS NOT NULL;
