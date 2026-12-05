-- Dados do solicitante do pedido de orçamento (nome e telefone).
ALTER TABLE pedido_orcamento ADD COLUMN IF NOT EXISTS solicitante_nome VARCHAR(160);
ALTER TABLE pedido_orcamento ADD COLUMN IF NOT EXISTS solicitante_telefone VARCHAR(20);
