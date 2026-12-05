-- Nome do fornecedor associado ao gasto, quando aplicável.
ALTER TABLE gasto ADD COLUMN IF NOT EXISTS fornecedor_nome VARCHAR(160);

UPDATE gasto g
   SET fornecedor_nome = (
       SELECT f.nome
         FROM locacao_ferramenta l
         JOIN fornecedor f ON f.id = l.fornecedor_id
        WHERE l.id = g.origem_id
   )
 WHERE g.origem_tipo = 'LOCACAO';

UPDATE gasto g
   SET fornecedor_nome = (
       SELECT p.favorecido_nome
         FROM pagamento p
        WHERE p.id = g.origem_id
   )
 WHERE g.origem_tipo = 'PAGAMENTO'
   AND EXISTS (
       SELECT 1
         FROM pagamento p
        WHERE p.id = g.origem_id
          AND p.tipo = 'ORDEM_COMPRA'
   );
