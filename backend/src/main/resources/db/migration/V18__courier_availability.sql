-- SCRUM-44 (US5.1): a courier switches "disponível" on and off; only available couriers get order offers.
-- No row means the courier never switched on, so they are unavailable.
CREATE TABLE courier_availability (
    courier_id BIGINT PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    available  BOOLEAN                  NOT NULL,
    changed_at TIMESTAMP WITH TIME ZONE NOT NULL
);
