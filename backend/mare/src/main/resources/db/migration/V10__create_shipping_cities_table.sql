-- V10: Cidades atendidas e taxa de frete por cidade

CREATE TABLE shipping_cities (
    id UUID PRIMARY KEY,
    city_name VARCHAR(100) NOT NULL,
    state VARCHAR(2) NOT NULL,
    normalized_city VARCHAR(100) NOT NULL,
    fee_cents INTEGER NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uk_shipping_cities_normalized_state UNIQUE (normalized_city, state)
);

INSERT INTO shipping_cities (id, city_name, state, normalized_city, fee_cents, is_active)
VALUES (
    '88888888-8888-8888-8888-888888888888',
    'Maceió',
    'AL',
    'maceio',
    700,
    TRUE
);
