-- SCRUM-52 (US8.2): where each building is entered, so couriers ride to the door, not to the middle.
-- Synthetic positions a few metres from each building, with a note to recognise the door.
ALTER TABLE buildings
    ADD COLUMN entrance_latitude  DOUBLE PRECISION,
    ADD COLUMN entrance_longitude DOUBLE PRECISION,
    ADD COLUMN entrance_note      VARCHAR(200),
    ADD CONSTRAINT buildings_entrance_whole CHECK (
        (entrance_latitude IS NULL) = (entrance_longitude IS NULL)
        AND (entrance_note IS NULL OR entrance_latitude IS NOT NULL));

UPDATE buildings
SET entrance_latitude  = latitude - 0.00018,
    entrance_longitude = longitude,
    entrance_note      = 'Entrada principal, virada a sul';

UPDATE buildings
SET entrance_latitude  = latitude - 0.00020,
    entrance_longitude = longitude + 0.00012,
    entrance_note      = 'Porta principal, junto ao parque de bicicletas'
WHERE name = 'Edifício 4 — DETI';

UPDATE buildings
SET entrance_latitude  = latitude + 0.00015,
    entrance_longitude = longitude,
    entrance_note      = 'Portaria do bloco, do lado da rua'
WHERE name LIKE 'Residências%';
