-- SCRUM-1133: who created each account, so the manager sees the accounts they created.
-- NULL for the seeded accounts and for self-service ones (e.g. courier applications).
ALTER TABLE users ADD COLUMN created_by BIGINT REFERENCES users (id) ON DELETE SET NULL;

CREATE INDEX idx_users_created_by ON users (created_by);
