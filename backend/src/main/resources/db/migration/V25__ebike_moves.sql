-- SCRUM-1130 (US7.13): e-bikes moved between stations by the operator, to balance the offer.
CREATE TABLE ebike_moves (
    id                BIGSERIAL    PRIMARY KEY,
    ebike_id          BIGINT       NOT NULL REFERENCES ebikes (id),
    ebike_code        VARCHAR(20)  NOT NULL,
    from_station_id   BIGINT       NOT NULL REFERENCES stations (id),
    from_station_name VARCHAR(100) NOT NULL,
    to_station_id     BIGINT       NOT NULL REFERENCES stations (id),
    to_station_name   VARCHAR(100) NOT NULL,
    moved_at          TIMESTAMP WITH TIME ZONE NOT NULL,
    moved_by          BIGINT       NOT NULL REFERENCES users (id),
    CHECK (from_station_id <> to_station_id)
);

CREATE INDEX ebike_moves_moved_at ON ebike_moves (moved_at DESC);
