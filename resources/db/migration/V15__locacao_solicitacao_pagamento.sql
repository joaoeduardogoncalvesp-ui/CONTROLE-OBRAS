-- Integração da locação com a solicitação de pagamento.
ALTER TABLE locacao_ferramenta
    DROP CONSTRAINT IF EXISTS ck_locacao_ferramenta_status;

ALTER TABLE locacao_ferramenta
    ADD CONSTRAINT ck_locacao_ferramenta_status
        CHECK (status IN ('PENDENTE', 'ENVIADA_PAGAMENTO', 'PAGO', 'ENCERRADA'));

ALTER TABLE ordem_compra
    ADD COLUMN IF NOT EXISTS descricao VARCHAR(200);

ALTER TABLE ordem_compra
    ADD COLUMN IF NOT EXISTS locacao_id BIGINT;

ALTER TABLE ordem_compra
    ADD CONSTRAINT fk_ordem_locacao
        FOREIGN KEY (locacao_id) REFERENCES locacao_ferramenta (id);

CREATE INDEX IF NOT EXISTS ix_ordem_locacao ON ordem_compra (locacao_id);
