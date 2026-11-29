-- Points of sale and menus (US2.1, US2.2; BR16). Reference data from Product Specs, 3.4.
CREATE TABLE vendors (
    id   BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE
);

CREATE TABLE vendor_hours (
    vendor_id BIGINT NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    opens_at  TIME   NOT NULL,
    closes_at TIME   NOT NULL,
    CHECK (opens_at < closes_at)
);

CREATE TABLE vendor_staff (
    vendor_id BIGINT NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    user_id   BIGINT NOT NULL REFERENCES users (id),
    PRIMARY KEY (vendor_id, user_id)
);

CREATE TABLE products (
    id          BIGSERIAL PRIMARY KEY,
    vendor_id   BIGINT        NOT NULL REFERENCES vendors (id),
    name        VARCHAR(100)  NOT NULL,
    description VARCHAR(300)  NOT NULL DEFAULT '',
    price       NUMERIC(8, 2) NOT NULL CHECK (price >= 0),
    sold_out    BOOLEAN       NOT NULL DEFAULT FALSE,
    UNIQUE (vendor_id, name)
);

INSERT INTO vendors (name) VALUES
    ('Cantina de Santiago'), ('Cantina do Crasto'), ('Snack-bar do DETI'), ('Bar da Biblioteca');

-- Weekdays (BR16): canteens 11:30–14:30 and 19:00–21:00; bars 11:30–14:30.
INSERT INTO vendor_hours (vendor_id, opens_at, closes_at)
SELECT id, '11:30', '14:30' FROM vendors;
INSERT INTO vendor_hours (vendor_id, opens_at, closes_at)
SELECT id, '19:00', '21:00' FROM vendors WHERE name LIKE 'Cantina%';

-- Two staff per point of sale.
INSERT INTO vendor_staff (vendor_id, user_id)
SELECT v.id, u.id FROM vendors v JOIN users u ON (v.name, u.email) IN (
    ('Cantina do Crasto',   'fernanda@ua.test'), ('Cantina do Crasto',   'staff2@ua.test'),
    ('Cantina de Santiago', 'staff3@ua.test'),   ('Cantina de Santiago', 'staff4@ua.test'),
    ('Snack-bar do DETI',   'staff5@ua.test'),   ('Snack-bar do DETI',   'staff6@ua.test'),
    ('Bar da Biblioteca',   'staff7@ua.test'),   ('Bar da Biblioteca',   'staff8@ua.test'));

-- Menus: 12 + 12 + 10 + 8 products.
INSERT INTO products (vendor_id, name, description, price)
SELECT v.id, p.name, p.description, p.price
FROM vendors v JOIN (VALUES
    ('Cantina de Santiago', 'Prato de carne',          'Prato do dia de carne, com sopa e pão',     3.10),
    ('Cantina de Santiago', 'Prato de peixe',          'Prato do dia de peixe, com sopa e pão',     3.10),
    ('Cantina de Santiago', 'Prato vegetariano',       'Prato do dia vegetariano, com sopa e pão',  3.10),
    ('Cantina de Santiago', 'Sopa do dia',             'Sopa de legumes',                           0.80),
    ('Cantina de Santiago', 'Salada mista',            'Alface, tomate, cenoura e milho',           1.60),
    ('Cantina de Santiago', 'Bifana no pão',           'Com mostarda',                              2.20),
    ('Cantina de Santiago', 'Massa à bolonhesa',       'Esparguete com molho de carne',             3.40),
    ('Cantina de Santiago', 'Arroz de pato',           'À moda da casa',                            3.90),
    ('Cantina de Santiago', 'Fruta da época',          'Peça de fruta',                             0.50),
    ('Cantina de Santiago', 'Arroz doce',              'Sobremesa da casa',                         0.90),
    ('Cantina de Santiago', 'Água 50 cl',              '',                                          0.60),
    ('Cantina de Santiago', 'Sumo natural',            'Laranja',                                   1.20),
    ('Cantina do Crasto',   'Prato de carne',          'Prato do dia de carne, com sopa e pão',     3.10),
    ('Cantina do Crasto',   'Prato de peixe',          'Prato do dia de peixe, com sopa e pão',     3.10),
    ('Cantina do Crasto',   'Prato vegetariano',       'Prato do dia vegetariano, com sopa e pão',  3.10),
    ('Cantina do Crasto',   'Sopa do dia',             'Sopa de legumes',                           0.80),
    ('Cantina do Crasto',   'Salada de atum',          'Atum, grão, ovo e alface',                  2.40),
    ('Cantina do Crasto',   'Francesinha',             'Com batata frita',                          4.50),
    ('Cantina do Crasto',   'Bacalhau com natas',      'Gratinado no forno',                        3.90),
    ('Cantina do Crasto',   'Frango assado',           'Com arroz e batata',                        3.50),
    ('Cantina do Crasto',   'Fruta da época',          'Peça de fruta',                             0.50),
    ('Cantina do Crasto',   'Mousse de chocolate',     'Sobremesa da casa',                         1.00),
    ('Cantina do Crasto',   'Água 50 cl',              '',                                          0.60),
    ('Cantina do Crasto',   'Refrigerante',            'Lata 33 cl',                                1.10),
    ('Snack-bar do DETI',   'Tosta mista',             'Fiambre e queijo',                          1.80),
    ('Snack-bar do DETI',   'Sandes de frango',        'Com alface e maionese',                     2.30),
    ('Snack-bar do DETI',   'Wrap vegetariano',        'Húmus e legumes grelhados',                 2.60),
    ('Snack-bar do DETI',   'Croissant misto',         'Fiambre e queijo',                          1.60),
    ('Snack-bar do DETI',   'Pizza fatia',             'Margherita',                                2.00),
    ('Snack-bar do DETI',   'Salada de massa',         'Massa, atum e legumes',                     2.80),
    ('Snack-bar do DETI',   'Iogurte com granola',     '',                                          1.40),
    ('Snack-bar do DETI',   'Café',                    'Expresso',                                  0.60),
    ('Snack-bar do DETI',   'Água 50 cl',              '',                                          0.60),
    ('Snack-bar do DETI',   'Sumo natural',            'Laranja',                                   1.20),
    ('Bar da Biblioteca',   'Sandes de queijo',        'Pão de mistura',                            1.50),
    ('Bar da Biblioteca',   'Tosta de atum',           '',                                          1.90),
    ('Bar da Biblioteca',   'Bolo do dia',             'Fatia',                                     1.20),
    ('Bar da Biblioteca',   'Pastel de nata',          '',                                          0.90),
    ('Bar da Biblioteca',   'Salada de fruta',         'Taça',                                      1.60),
    ('Bar da Biblioteca',   'Café',                    'Expresso',                                  0.60),
    ('Bar da Biblioteca',   'Chá',                     'Várias infusões',                           0.80),
    ('Bar da Biblioteca',   'Água 50 cl',              '',                                          0.60)
) AS p (vendor, name, description, price) ON p.vendor = v.name;
