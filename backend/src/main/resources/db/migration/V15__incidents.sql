-- Incidents reported by couriers, and orders closed by the assistance (SCRUM-62).
ALTER TABLE orders
    ADD COLUMN incident_kind        VARCHAR(20)
        CHECK (incident_kind IN ('CUSTOMER_ABSENT', 'ACCIDENT', 'OTHER')),
    ADD COLUMN incident_description VARCHAR(300),
    ADD COLUMN incident_at          TIMESTAMP WITH TIME ZONE,
    ADD COLUMN assisted_by          BIGINT REFERENCES users (id),
    ADD COLUMN assistance_reason    VARCHAR(300),
    ADD COLUMN assisted_at          TIMESTAMP WITH TIME ZONE;
