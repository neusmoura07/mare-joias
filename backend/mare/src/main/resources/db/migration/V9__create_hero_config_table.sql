-- V9: Configuração editável do banner principal (Hero) da home

CREATE TABLE hero_config (
    id UUID PRIMARY KEY,
    collection_label VARCHAR(100) NOT NULL,
    title VARCHAR(120) NOT NULL,
    subtitle VARCHAR(255) NOT NULL,
    image_url VARCHAR(500),
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

INSERT INTO hero_config (id, collection_label, title, subtitle, image_url)
VALUES (
    '99999999-9999-9999-9999-999999999999',
    'Coleção 01 · Estado líquido',
    'Prata em movimento.',
    'Formas livres, brilho intenso e peças que acompanham cada versão de você.',
    NULL
);
