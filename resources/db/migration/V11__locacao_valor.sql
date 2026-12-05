-- Valor da locação de ferramentas e equipamentos.
ALTER TABLE locacao_ferramenta ADD COLUMN IF NOT EXISTS valor NUMERIC(12, 2) NOT NULL DEFAULT 0;

ALTER TABLE locacao_ferramenta
    ADD CONSTRAINT ck_locacao_ferramenta_valor CHECK (valor >= 0);
