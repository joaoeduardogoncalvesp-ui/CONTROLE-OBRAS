-- Novo status do pedido de orçamento: PEDIDO_FATURADO, aplicado quando a
-- solicitação de pagamento gerada pelo pedido é paga.

ALTER TABLE pedido_orcamento DROP CONSTRAINT IF EXISTS ck_pedido_status;

ALTER TABLE pedido_orcamento ADD CONSTRAINT ck_pedido_status
    CHECK (status IN ('ENVIADO', 'VIROU_ORDEM', 'PEDIDO_FATURADO', 'CANCELADO'));
