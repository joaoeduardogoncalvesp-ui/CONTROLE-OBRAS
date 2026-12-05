-- O funcionário também pode informar um telefone para contato.
ALTER TABLE funcionario ADD COLUMN IF NOT EXISTS telefone VARCHAR(20);
