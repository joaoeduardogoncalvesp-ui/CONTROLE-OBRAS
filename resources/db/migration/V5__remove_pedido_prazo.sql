-- O pedido de orçamento não controla mais prazo nem limite de resposta.
ALTER TABLE pedido_orcamento DROP COLUMN IF EXISTS prazo;
ALTER TABLE pedido_orcamento DROP COLUMN IF EXISTS data_limite;
