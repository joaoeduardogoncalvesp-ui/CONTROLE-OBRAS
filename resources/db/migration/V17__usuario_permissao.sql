-- Permissões de tela por usuário.
-- ADMIN continua com acesso total; GESTOR/FINANCEIRO/ALMOXARIFADO recebem o
-- conjunto equivalente ao comportamento anterior. Usuários novos (USUARIO)
-- recebem exatamente as permissões marcadas no cadastro.

create table usuario_permissao (
    usuario_id bigint not null,
    permissao varchar(40) not null,
    primary key (usuario_id, permissao),
    constraint fk_usuario_permissao_usuario
        foreign key (usuario_id) references usuario (id) on delete cascade
);

-- ADMIN: todas as telas operacionais.
insert into usuario_permissao (usuario_id, permissao)
select id, 'PAINEL' from usuario where perfil = 'ADMIN';
insert into usuario_permissao (usuario_id, permissao)
select id, 'DIARIAS' from usuario where perfil = 'ADMIN';
insert into usuario_permissao (usuario_id, permissao)
select id, 'PAGAMENTOS' from usuario where perfil = 'ADMIN';
insert into usuario_permissao (usuario_id, permissao)
select id, 'GASTOS' from usuario where perfil = 'ADMIN';
insert into usuario_permissao (usuario_id, permissao)
select id, 'COMPRAS' from usuario where perfil = 'ADMIN';
insert into usuario_permissao (usuario_id, permissao)
select id, 'PRESTACOES' from usuario where perfil = 'ADMIN';
insert into usuario_permissao (usuario_id, permissao)
select id, 'FERRAMENTAS' from usuario where perfil = 'ADMIN';
insert into usuario_permissao (usuario_id, permissao)
select id, 'LOCACOES' from usuario where perfil = 'ADMIN';
insert into usuario_permissao (usuario_id, permissao)
select id, 'OBRAS' from usuario where perfil = 'ADMIN';
insert into usuario_permissao (usuario_id, permissao)
select id, 'FORNECEDORES' from usuario where perfil = 'ADMIN';
insert into usuario_permissao (usuario_id, permissao)
select id, 'FUNCIONARIOS' from usuario where perfil = 'ADMIN';

-- GESTOR e FINANCEIRO: telas operacionais equivalentes.
insert into usuario_permissao (usuario_id, permissao)
select id, 'PAINEL' from usuario where perfil in ('GESTOR', 'FINANCEIRO');
insert into usuario_permissao (usuario_id, permissao)
select id, 'DIARIAS' from usuario where perfil in ('GESTOR', 'FINANCEIRO');
insert into usuario_permissao (usuario_id, permissao)
select id, 'PAGAMENTOS' from usuario where perfil in ('GESTOR', 'FINANCEIRO');
insert into usuario_permissao (usuario_id, permissao)
select id, 'GASTOS' from usuario where perfil in ('GESTOR', 'FINANCEIRO');
insert into usuario_permissao (usuario_id, permissao)
select id, 'COMPRAS' from usuario where perfil in ('GESTOR', 'FINANCEIRO');
insert into usuario_permissao (usuario_id, permissao)
select id, 'PRESTACOES' from usuario where perfil in ('GESTOR', 'FINANCEIRO');
insert into usuario_permissao (usuario_id, permissao)
select id, 'LOCACOES' from usuario where perfil in ('GESTOR', 'FINANCEIRO');

-- ALMOXARIFADO: compras, ferramentas e locações.
insert into usuario_permissao (usuario_id, permissao)
select id, 'PAINEL' from usuario where perfil = 'ALMOXARIFADO';
insert into usuario_permissao (usuario_id, permissao)
select id, 'COMPRAS' from usuario where perfil = 'ALMOXARIFADO';
insert into usuario_permissao (usuario_id, permissao)
select id, 'FERRAMENTAS' from usuario where perfil = 'ALMOXARIFADO';
insert into usuario_permissao (usuario_id, permissao)
select id, 'LOCACOES' from usuario where perfil = 'ALMOXARIFADO';
