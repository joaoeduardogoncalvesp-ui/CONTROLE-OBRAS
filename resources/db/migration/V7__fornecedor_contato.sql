-- Nome da pessoa de contato do fornecedor.
ALTER TABLE fornecedor ADD COLUMN IF NOT EXISTS contato VARCHAR(160);
