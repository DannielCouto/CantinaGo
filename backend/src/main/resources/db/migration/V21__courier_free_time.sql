-- SCRUM-45 (US5.2): the courier's weekly free time (a plan; offers still follow the availability switch).

CREATE TABLE courier_free_time (
    id          BIGSERIAL PRIMARY KEY,
    courier_id  BIGINT   NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    day_of_week SMALLINT NOT NULL CHECK (day_of_week BETWEEN 1 AND 7),
    starts_at   TIME     NOT NULL,
    ends_at     TIME     NOT NULL,
    CHECK (starts_at < ends_at)
);

CREATE INDEX idx_courier_free_time_courier ON courier_free_time (courier_id);
