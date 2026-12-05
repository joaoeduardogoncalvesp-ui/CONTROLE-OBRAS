-- Data de criação das diárias, exibida no cabeçalho dos relatórios em PDF.

ALTER TABLE diaria
    ADD COLUMN IF NOT EXISTS criado_em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;
