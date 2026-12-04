-- Usage rules set by the institutional client (US7.14). One row; initial values from Product Specs, 3.2.
CREATE TABLE usage_rules (
    id                       BIGINT        PRIMARY KEY CHECK (id = 1),
    max_rental_minutes       INT           NOT NULL CHECK (max_rental_minutes > 0),
    min_battery              INT           NOT NULL CHECK (min_battery BETWEEN 0 AND 100),
    reservation_minutes      INT           NOT NULL CHECK (reservation_minutes > 0),
    deposit                  NUMERIC(8, 2) NOT NULL CHECK (deposit >= 0),
    overtime_block_minutes   INT           NOT NULL CHECK (overtime_block_minutes > 0),
    overtime_block_price     NUMERIC(8, 2) NOT NULL CHECK (overtime_block_price >= 0),
    safety_training_required BOOLEAN       NOT NULL
);

INSERT INTO usage_rules VALUES (1, 120, 20, 15, 10.00, 15, 0.50, TRUE);
