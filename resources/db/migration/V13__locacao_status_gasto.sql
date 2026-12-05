-- Status da locação e integração com os gastos da obra.
ALTER TABLE locacao_ferramenta
    ADD COLUMN IF NOT EXISTS status VARCHAR(20) NOT NULL DEFAULT 'PENDENTE';

ALTER TABLE locacao_ferramenta
    ADD CONSTRAINT ck_locacao_ferramenta_status CHECK (status IN ('PENDENTE', 'PAGO'));

ALTER TABLE gasto DROP CONSTRAINT IF EXISTS ck_gasto_categoria;
ALTER TABLE gasto
    ADD CONSTRAINT ck_gasto_categoria CHECK (categoria IN
        ('DIARIA', 'COMPRA', 'ALIMENTACAO', 'TRANSPORTE', 'MATERIAL',
         'SERVICO', 'OUTRO', 'LOCACAO'));

ALTER TABLE gasto DROP CONSTRAINT IF EXISTS ck_gasto_origem;
ALTER TABLE gasto
    ADD CONSTRAINT ck_gasto_origem CHECK (origem_tipo IN ('PAGAMENTO', 'LANCAMENTO', 'LOCACAO'));
