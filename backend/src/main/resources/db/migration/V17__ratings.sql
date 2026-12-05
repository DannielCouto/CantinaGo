-- The customer's rating of a delivery (SCRUM-60).
ALTER TABLE orders
    ADD COLUMN rating         INT      CHECK (rating BETWEEN 1 AND 5),
    ADD COLUMN rating_comment VARCHAR(300),
    ADD COLUMN rated_at       TIMESTAMP WITH TIME ZONE;

CREATE INDEX idx_orders_courier_rating ON orders (courier_id) WHERE rating IS NOT NULL;
