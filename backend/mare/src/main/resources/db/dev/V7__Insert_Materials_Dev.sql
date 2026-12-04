-- V7__Insert_Materials_Dev.sql
-- Carga inicial de materiais para desenvolvimento e vinculação aos produtos iniciais

INSERT INTO materials (id, name, slug, is_active) VALUES
    ('44444444-4444-4444-4444-444444444441', 'Prata 925', 'prata-925', TRUE),
    ('44444444-4444-4444-4444-444444444442', 'Ouro 18k', 'ouro-18k', TRUE),
    ('44444444-4444-4444-4444-444444444443', 'Aço Inox', 'aco-inox', TRUE),
    ('44444444-4444-4444-4444-444444444444', 'Banho de Ouro', 'banho-de-ouro', TRUE);

UPDATE products p
SET material_id = (SELECT m.id FROM materials m WHERE m.name = p.material)
WHERE p.material_id IS NULL
  AND EXISTS (SELECT 1 FROM materials m WHERE m.name = p.material);
