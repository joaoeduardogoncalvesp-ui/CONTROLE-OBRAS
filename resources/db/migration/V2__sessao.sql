-- Sessões de acesso (RNF03).
-- O token vai em cookie HttpOnly; o token CSRF em cookie legível pelo JS
-- e precisa ser repetido no cabeçalho X-CSRF-Token (double submit).

CREATE TABLE sessao (
    token       VARCHAR(64) PRIMARY KEY,
    usuario_id  BIGINT      NOT NULL,
    csrf_token  VARCHAR(64) NOT NULL,
    criado_em   TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expira_em   TIMESTAMP   NOT NULL,
    CONSTRAINT fk_sessao_usuario FOREIGN KEY (usuario_id) REFERENCES usuario (id)
);

CREATE INDEX ix_sessao_usuario ON sessao (usuario_id);
CREATE INDEX ix_sessao_expira ON sessao (expira_em);
