-- Menus of the day (US2.1): the weekdays a dish is served on. A product without days is served every day.
CREATE TABLE product_days (
    product_id BIGINT      NOT NULL REFERENCES products (id) ON DELETE CASCADE,
    weekday    VARCHAR(10) NOT NULL
        CHECK (weekday IN ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY')),
    PRIMARY KEY (product_id, weekday)
);

INSERT INTO product_days (product_id, weekday)
SELECT p.id, d.weekday
FROM products p JOIN vendors v ON v.id = p.vendor_id JOIN (VALUES
    ('Cantina do Crasto',   'Frango assado',      'MONDAY'),
    ('Cantina do Crasto',   'Francesinha',        'TUESDAY'),
    ('Cantina do Crasto',   'Bacalhau com natas', 'WEDNESDAY'),
    ('Cantina do Crasto',   'Francesinha',        'THURSDAY'),
    ('Cantina do Crasto',   'Bacalhau com natas', 'FRIDAY'),
    ('Cantina de Santiago', 'Massa à bolonhesa',  'MONDAY'),
    ('Cantina de Santiago', 'Arroz de pato',      'TUESDAY'),
    ('Cantina de Santiago', 'Massa à bolonhesa',  'WEDNESDAY'),
    ('Cantina de Santiago', 'Arroz de pato',      'THURSDAY'),
    ('Cantina de Santiago', 'Massa à bolonhesa',  'FRIDAY')
) AS d (vendor, product, weekday) ON d.vendor = v.name AND d.product = p.name;
