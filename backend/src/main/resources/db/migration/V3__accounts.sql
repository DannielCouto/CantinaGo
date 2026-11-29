-- Accounts and roles (US1.1, US1.4, US1.5).
CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    name          VARCHAR(100) NOT NULL,
    email         VARCHAR(150) NOT NULL,
    password_hash VARCHAR(100)
);

CREATE UNIQUE INDEX uq_users_email ON users (LOWER(email));

CREATE TABLE user_roles (
    user_id BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role    VARCHAR(20) NOT NULL
        CHECK (role IN ('CUSTOMER', 'COURIER', 'STAFF', 'OPERATOR', 'TECHNICIAN', 'MANAGER', 'ADMIN')),
    PRIMARY KEY (user_id, role)
);

-- Synthetic reference accounts (Product Specs, 3.4). No passwords here: DEMO_PASSWORD sets them at
-- startup (DemoPasswordInitializer). The .test domain is reserved, so no address is real.
INSERT INTO users (name, email) VALUES
    ('Marta Ribeiro',  'marta@ua.test'),
    ('Sofia Martins',  'sofia@ua.test'),
    ('João Pereira',   'joao@ua.test'),
    ('Técnico 2',      'tecnico2@ua.test'),
    ('Administrador',  'admin@ua.test'),
    ('Tiago Almeida',  'tiago@ua.test'),
    ('Inês Carvalho',  'ines@ua.test'),
    ('Rui Matos',      'rui@ua.test'),
    ('Fernanda Sousa', 'fernanda@ua.test');

INSERT INTO user_roles (user_id, role)
SELECT u.id, r.role
FROM users u
JOIN (VALUES
    ('marta@ua.test',    'MANAGER'),
    ('sofia@ua.test',    'OPERATOR'),
    ('joao@ua.test',     'TECHNICIAN'),
    ('tecnico2@ua.test', 'TECHNICIAN'),
    ('admin@ua.test',    'ADMIN'),
    ('tiago@ua.test',    'COURIER'),
    ('tiago@ua.test',    'CUSTOMER'),
    ('ines@ua.test',     'CUSTOMER'),
    ('rui@ua.test',      'CUSTOMER'),
    ('fernanda@ua.test', 'STAFF')
) AS r (email, role) ON r.email = u.email;

-- 14 more approved couriers (15 in total, also customers), 38 more customers (40 with Inês and
-- Rui), 7 more staff (2 per point of sale).
INSERT INTO users (name, email)
SELECT 'Estafeta ' || n, 'estafeta' || n || '@ua.test' FROM generate_series(2, 15) AS n;
INSERT INTO user_roles (user_id, role)
SELECT id, 'COURIER' FROM users WHERE email LIKE 'estafeta%@ua.test';
INSERT INTO user_roles (user_id, role)
SELECT id, 'CUSTOMER' FROM users WHERE email LIKE 'estafeta%@ua.test';

INSERT INTO users (name, email)
SELECT 'Cliente ' || n, 'cliente' || n || '@ua.test' FROM generate_series(3, 40) AS n;
INSERT INTO user_roles (user_id, role)
SELECT id, 'CUSTOMER' FROM users WHERE email LIKE 'cliente%@ua.test';

INSERT INTO users (name, email)
SELECT 'Staff ' || n, 'staff' || n || '@ua.test' FROM generate_series(2, 8) AS n;
INSERT INTO user_roles (user_id, role)
SELECT id, 'STAFF' FROM users WHERE email LIKE 'staff%@ua.test';
