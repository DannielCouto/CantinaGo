-- Reservations and rentals of e-bikes (US7.1, US7.5; BR2, BR6, BR7).
CREATE TABLE reservations (
    id         BIGSERIAL PRIMARY KEY,
    courier_id BIGINT      NOT NULL REFERENCES users (id),
    ebike_id   BIGINT      NOT NULL REFERENCES ebikes (id),
    ebike_code VARCHAR(20) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    status     VARCHAR(20) NOT NULL CHECK (status IN ('ACTIVE', 'CANCELLED', 'EXPIRED', 'CONVERTED'))
);

-- BR7: one active reservation per courier, and one per e-bike, even under concurrent requests.
CREATE UNIQUE INDEX uq_reservations_active_courier ON reservations (courier_id) WHERE status = 'ACTIVE';
CREATE UNIQUE INDEX uq_reservations_active_ebike ON reservations (ebike_id) WHERE status = 'ACTIVE';
CREATE INDEX idx_reservations_expiry ON reservations (expires_at) WHERE status = 'ACTIVE';

CREATE TABLE rentals (
    id                 BIGSERIAL PRIMARY KEY,
    courier_id         BIGINT      NOT NULL REFERENCES users (id),
    ebike_id           BIGINT      NOT NULL REFERENCES ebikes (id),
    ebike_code         VARCHAR(20) NOT NULL,
    start_station_id   BIGINT REFERENCES stations (id),
    started_at         TIMESTAMP WITH TIME ZONE NOT NULL,
    max_rental_minutes INT         NOT NULL CHECK (max_rental_minutes > 0),
    end_station_id     BIGINT REFERENCES stations (id),
    ended_at           TIMESTAMP WITH TIME ZONE,
    status             VARCHAR(20) NOT NULL CHECK (status IN ('ACTIVE', 'ENDED'))
);

-- BR7: one active rental per courier, and one per e-bike.
CREATE UNIQUE INDEX uq_rentals_active_courier ON rentals (courier_id) WHERE status = 'ACTIVE';
CREATE UNIQUE INDEX uq_rentals_active_ebike ON rentals (ebike_id) WHERE status = 'ACTIVE';
CREATE INDEX idx_rentals_courier ON rentals (courier_id, started_at DESC);
