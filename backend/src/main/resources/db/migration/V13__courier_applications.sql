-- Courier applications (US1.2, US1.3, BR11): pending until the service manager decides. Only
-- approval adds the COURIER role, so a pending candidate cannot take orders.
CREATE TABLE courier_applications (
    id               BIGSERIAL    PRIMARY KEY,
    user_id          BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    student_number   VARCHAR(6)   NOT NULL CHECK (student_number ~ '^[0-9]{5,6}$'),
    status           VARCHAR(10)  NOT NULL CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    applied_at       TIMESTAMPTZ  NOT NULL,
    decided_at       TIMESTAMPTZ,
    decided_by       BIGINT       REFERENCES users (id),
    rejection_reason VARCHAR(300)
);

-- One pending application per user.
CREATE UNIQUE INDEX uq_courier_applications_pending ON courier_applications (user_id) WHERE status = 'PENDING';
CREATE INDEX idx_courier_applications_status ON courier_applications (status, applied_at);

-- Reference data (Product Specs, 3.4): 3 pending applications.
INSERT INTO courier_applications (user_id, student_number, status, applied_at)
SELECT u.id, a.student_number, 'PENDING', now() - INTERVAL '1 day'
FROM users u
JOIN (VALUES
    ('cliente3@ua.test', '112233'),
    ('cliente4@ua.test', '112234'),
    ('cliente5@ua.test', '98765')
) AS a (email, student_number) ON a.email = u.email;
