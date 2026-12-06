-- US2.3, BR16: the hours in which a point of sale takes orders, within its service hours.
-- They start as the whole service; the staff narrow them.
CREATE TABLE vendor_order_hours (
    vendor_id BIGINT NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    opens_at  TIME   NOT NULL,
    closes_at TIME   NOT NULL,
    CHECK (opens_at < closes_at)
);

INSERT INTO vendor_order_hours (vendor_id, opens_at, closes_at)
SELECT vendor_id, opens_at, closes_at FROM vendor_hours;
