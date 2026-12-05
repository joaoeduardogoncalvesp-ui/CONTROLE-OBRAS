-- Novo perfil USUARIO, com permissões de tela escolhidas individualmente.
alter table usuario drop constraint ck_usuario_perfil;
alter table usuario add constraint ck_usuario_perfil
    check (perfil in ('ADMIN', 'USUARIO', 'GESTOR', 'FINANCEIRO', 'ALMOXARIFADO'));
