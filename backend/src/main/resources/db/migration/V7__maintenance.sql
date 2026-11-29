-- Maintenance with SLA (US7.2, US7.10, US7.11, US7.12; BR9, BR12).
ALTER TABLE usage_rules
    ADD COLUMN sla_normal_hours   INT NOT NULL DEFAULT 24 CHECK (sla_normal_hours > 0),
    ADD COLUMN sla_critical_hours INT NOT NULL DEFAULT 4 CHECK (sla_critical_hours > 0);

-- A ticket opened while the bike was in use: it goes to maintenance when returned.
ALTER TABLE ebikes ADD COLUMN maintenance_pending BOOLEAN NOT NULL DEFAULT FALSE;

-- US7.2: a fault reported in the first minutes cancels the use.
ALTER TABLE rentals DROP CONSTRAINT rentals_status_check;
ALTER TABLE rentals ADD CONSTRAINT rentals_status_check CHECK (status IN ('ACTIVE', 'ENDED', 'CANCELLED'));

CREATE TABLE tickets (
    id            BIGSERIAL PRIMARY KEY,
    ebike_id      BIGINT       NOT NULL REFERENCES ebikes (id),
    ebike_code    VARCHAR(20)  NOT NULL,
    severity      VARCHAR(20)  NOT NULL CHECK (severity IN ('NORMAL', 'CRITICAL')),
    description   VARCHAR(500) NOT NULL,
    source        VARCHAR(20)  NOT NULL CHECK (source IN ('OPERATOR', 'COURIER', 'TELEMETRY')),
    opened_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    sla_deadline  TIMESTAMP WITH TIME ZONE NOT NULL,
    technician_id BIGINT REFERENCES users (id),
    closed_at     TIMESTAMP WITH TIME ZONE,
    intervention  VARCHAR(500),
    status        VARCHAR(20)  NOT NULL CHECK (status IN ('OPEN', 'ASSIGNED', 'CLOSED'))
);

-- One open ticket per e-bike, even when the telemetry repeats a fault concurrently.
CREATE UNIQUE INDEX uq_tickets_open_ebike ON tickets (ebike_id) WHERE status <> 'CLOSED';
CREATE INDEX idx_tickets_deadline ON tickets (sla_deadline) WHERE status <> 'CLOSED';
CREATE INDEX idx_tickets_technician ON tickets (technician_id, sla_deadline);
