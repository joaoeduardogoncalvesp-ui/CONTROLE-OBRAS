-- Data de criação dos fornecedores e funcionários, exibida no cabeçalho
-- dos respectivos relatórios em PDF.

ALTER TABLE fornecedor
    ADD COLUMN IF NOT EXISTS criado_em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE funcionario
    ADD COLUMN IF NOT EXISTS criado_em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP;
