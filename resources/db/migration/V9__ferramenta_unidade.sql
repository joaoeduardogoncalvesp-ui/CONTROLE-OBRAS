-- Ferramentas passam a ter unidade de medida; a categoria foi removida.
ALTER TABLE ferramenta ADD COLUMN IF NOT EXISTS unidade VARCHAR(20) NOT NULL DEFAULT 'UN';
ALTER TABLE ferramenta DROP COLUMN IF EXISTS categoria;
