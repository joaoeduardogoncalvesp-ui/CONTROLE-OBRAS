-- Data de criação dos usuários, exibida no cabeçalho do relatório em PDF.

ALTER TABLE usuario
    ADD COLUMN IF NOT EXISTS criado_em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;
