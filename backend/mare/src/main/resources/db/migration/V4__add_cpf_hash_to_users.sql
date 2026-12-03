-- V4: Blind index determinístico (HMAC-SHA256) para busca/unicidade do CPF sem expor texto claro

ALTER TABLE users ADD COLUMN cpf_hash VARCHAR(64) UNIQUE;
