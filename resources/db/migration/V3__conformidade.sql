-- Ajustes de conformidade com a ERS.
-- A sessão passa a guardar a obra atualmente selecionada (RF08).
ALTER TABLE sessao ADD COLUMN IF NOT EXISTS obra_id BIGINT;
ALTER TABLE sessao
    ADD CONSTRAINT fk_sessao_obra FOREIGN KEY (obra_id) REFERENCES obra (id) ON DELETE SET NULL;

-- O funcionário também informa o tipo da chave PIX, permitindo validar o formato (D09).
ALTER TABLE funcionario ADD COLUMN IF NOT EXISTS tipo_chave_pix VARCHAR(20);

-- O banco guarda o tamanho dos anexos, além de caminho e tipo (RNF06).
ALTER TABLE ordem_compra ADD COLUMN IF NOT EXISTS anexo_tamanho BIGINT;
ALTER TABLE prestacao_lancamento ADD COLUMN IF NOT EXISTS anexo_tipo VARCHAR(40);
ALTER TABLE prestacao_lancamento ADD COLUMN IF NOT EXISTS anexo_tamanho BIGINT;

CREATE INDEX IF NOT EXISTS ix_sessao_obra ON sessao (obra_id);
