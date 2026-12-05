-- Assunto da solicitação de pagamento (ordem de compra), editável na tela.

ALTER TABLE ordem_compra ADD COLUMN IF NOT EXISTS assunto VARCHAR(160);
