-- Meal orders (US3.1, US3.2, US3.3, US3.5, US8.1; BR10, BR13, BR15, BR16).

-- Delivery rules set by the institutional client (Product Specs 3.2). Campus centre: Reitoria.
CREATE TABLE order_rules (
    id                     BIGINT        PRIMARY KEY CHECK (id = 1),
    service_radius_km      NUMERIC(5, 2) NOT NULL CHECK (service_radius_km > 0),
    campus_latitude        DOUBLE PRECISION NOT NULL,
    campus_longitude       DOUBLE PRECISION NOT NULL,
    campus_fee             NUMERIC(8, 2) NOT NULL CHECK (campus_fee >= 0),
    address_fee            NUMERIC(8, 2) NOT NULL CHECK (address_fee >= 0),
    min_lead_minutes       INT           NOT NULL CHECK (min_lead_minutes >= 0),
    max_orders_normal_bike INT           NOT NULL CHECK (max_orders_normal_bike > 0),
    max_orders_cargo_bike  INT           NOT NULL CHECK (max_orders_cargo_bike > 0),
    accept_seconds         INT           NOT NULL CHECK (accept_seconds > 0)
);
INSERT INTO order_rules VALUES (1, 2.0, 40.63128, -8.65744, 1.50, 2.50, 30, 2, 4, 60);

-- US8.1: 20 campus buildings with rooms (synthetic numbering).
CREATE TABLE buildings (
    id        BIGSERIAL PRIMARY KEY,
    name      VARCHAR(100)     NOT NULL UNIQUE,
    latitude  DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL
);

CREATE TABLE building_rooms (
    building_id BIGINT      NOT NULL REFERENCES buildings (id) ON DELETE CASCADE,
    position    INT         NOT NULL,
    room        VARCHAR(30) NOT NULL,
    PRIMARY KEY (building_id, position),
    UNIQUE (building_id, room)
);

INSERT INTO buildings (name, latitude, longitude) VALUES
    ('Edifício 1 — Reitoria',               40.63128, -8.65744),
    ('Edifício 2 — Departamento de Física', 40.63010, -8.65790),
    ('Edifício 3 — Matemática',             40.63060, -8.65870),
    ('Edifício 4 — DETI',                   40.63331, -8.65954),
    ('Edifício 5 — Biologia',               40.63390, -8.65850),
    ('Edifício 6 — Geociências',            40.63300, -8.65780),
    ('Edifício 7 — Química',                40.63240, -8.65690),
    ('Edifício 8 — Línguas e Culturas',     40.62970, -8.65610),
    ('Edifício 9 — Comunicação e Arte',     40.62930, -8.65530),
    ('Edifício 10 — Economia e Gestão',     40.62880, -8.65700),
    ('Edifício 11 — Educação e Psicologia', 40.62840, -8.65800),
    ('Edifício 12 — Ciências Sociais',      40.62800, -8.65880),
    ('Edifício 13 — Engenharia Civil',      40.63440, -8.65720),
    ('Edifício 14 — Engenharia Mecânica',   40.63500, -8.65620),
    ('Edifício 15 — Ambiente e Ordenamento',40.63470, -8.65520),
    ('Edifício 16 — Materiais e Cerâmica',  40.63410, -8.65450),
    ('Edifício 17 — Biblioteca',            40.63106, -8.65928),
    ('Edifício 18 — Complexo Pedagógico',   40.63000, -8.65960),
    ('Residências de Santiago — Bloco A',   40.62998, -8.66147),
    ('Residências de Santiago — Bloco B',   40.62960, -8.66190);

-- Rooms: <building>.<floor>.<number>, 3 floors x 4 rooms; residences: entrance and floors.
INSERT INTO building_rooms (building_id, position, room)
SELECT b.id, (f - 1) * 4 + r - 1,
       split_part(split_part(b.name, ' — ', 1), ' ', 2) || '.' || f || '.' || lpad((r * 3 + 2)::text, 2, '0')
FROM buildings b, generate_series(1, 3) AS f, generate_series(1, 4) AS r
WHERE b.name LIKE 'Edifício%';
-- The room of scenario C1 (Prof. Rui's office).
INSERT INTO building_rooms (building_id, position, room)
SELECT id, 12, '4.2.15' FROM buildings WHERE name = 'Edifício 4 — DETI';

INSERT INTO building_rooms (building_id, position, room)
SELECT b.id, p.position, p.room
FROM buildings b, (VALUES (0, 'Entrada'), (1, 'Piso 1'), (2, 'Piso 2'), (3, 'Piso 3')) AS p (position, room)
WHERE b.name LIKE 'Residências%';

CREATE TABLE orders (
    id             BIGSERIAL PRIMARY KEY,
    customer_id    BIGINT        NOT NULL REFERENCES users (id),
    vendor_id      BIGINT        NOT NULL REFERENCES vendors (id),
    vendor_name    VARCHAR(100)  NOT NULL,
    status         VARCHAR(20)   NOT NULL CHECK (status IN
        ('AWAITING_PAYMENT', 'PAID', 'READY', 'ASSIGNED', 'PICKED_UP', 'DELIVERED', 'CANCELLED')),
    location_kind  VARCHAR(10)   NOT NULL CHECK (location_kind IN ('CAMPUS', 'ADDRESS')),
    building_id    BIGINT REFERENCES buildings (id),
    building_name  VARCHAR(100),
    room           VARCHAR(30),
    address        VARCHAR(200),
    latitude       DOUBLE PRECISION NOT NULL,
    longitude      DOUBLE PRECISION NOT NULL,
    deliver_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL,
    items_total    NUMERIC(8, 2) NOT NULL CHECK (items_total >= 0),
    delivery_fee   NUMERIC(8, 2) NOT NULL CHECK (delivery_fee >= 0),
    tip            NUMERIC(8, 2) NOT NULL DEFAULT 0 CHECK (tip >= 0),
    payment_method VARCHAR(10) CHECK (payment_method IN ('MBWAY', 'CARD')),
    delivery_code  VARCHAR(4)    NOT NULL CHECK (delivery_code ~ '^[0-9]{4}$'),
    pickup_token   VARCHAR(40)   NOT NULL UNIQUE
);

CREATE INDEX idx_orders_customer ON orders (customer_id, created_at DESC);
CREATE INDEX idx_orders_vendor_status ON orders (vendor_id, status, deliver_at);

CREATE TABLE order_lines (
    order_id     BIGINT        NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    position     INT           NOT NULL,
    product_id   BIGINT        NOT NULL REFERENCES products (id),
    product_name VARCHAR(100)  NOT NULL,
    unit_price   NUMERIC(8, 2) NOT NULL CHECK (unit_price >= 0),
    quantity     INT           NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (order_id, position)
);

ALTER TABLE charges ADD COLUMN order_id BIGINT REFERENCES orders (id);
CREATE INDEX idx_charges_order ON charges (order_id);
CREATE UNIQUE INDEX uq_charges_order_type ON charges (order_id, type) WHERE order_id IS NOT NULL;
