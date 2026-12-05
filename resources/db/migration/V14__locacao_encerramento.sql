-- Encerramento da locação e vínculo entre a locação paga e a próxima gerada.
ALTER TABLE locacao_ferramenta
    ADD COLUMN IF NOT EXISTS locacao_anterior_id BIGINT;

ALTER TABLE locacao_ferramenta
    ADD CONSTRAINT fk_locacao_ferramenta_anterior
        FOREIGN KEY (locacao_anterior_id) REFERENCES locacao_ferramenta (id);

ALTER TABLE locacao_ferramenta
    DROP CONSTRAINT IF EXISTS ck_locacao_ferramenta_status;

ALTER TABLE locacao_ferramenta
    ADD CONSTRAINT ck_locacao_ferramenta_status
        CHECK (status IN ('PENDENTE', 'PAGO', 'ENCERRADA'));

CREATE INDEX IF NOT EXISTS ix_locacao_ferramenta_anterior
    ON locacao_ferramenta (locacao_anterior_id);
