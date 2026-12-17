-- V11: Configuração global de frete grátis (gerenciável pelo Admin)

CREATE TABLE shipping_config (
    id UUID PRIMARY KEY,
    free_shipping_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    free_shipping_min_cents INTEGER NOT NULL DEFAULT 19999
);

INSERT INTO shipping_config (id, free_shipping_enabled, free_shipping_min_cents)
VALUES (
    '99999999-9999-9999-9999-999999999999',
    TRUE,
    19999
);
