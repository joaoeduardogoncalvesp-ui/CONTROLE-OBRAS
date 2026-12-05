-- Recorrência do vencimento da locação: diária, semanal, quinzenal ou mensal.
ALTER TABLE locacao_ferramenta
    ADD COLUMN IF NOT EXISTS recorrencia VARCHAR(20) NOT NULL DEFAULT 'MENSAL';

ALTER TABLE locacao_ferramenta
    ADD CONSTRAINT ck_locacao_ferramenta_recorrencia
        CHECK (recorrencia IN ('DIARIA', 'SEMANAL', 'QUINZENAL', 'MENSAL'));
