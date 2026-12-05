-- Fornecedores podem atender uma ou mais obras.
create table fornecedor_obra (
    fornecedor_id bigint not null,
    obra_id bigint not null,
    primary key (fornecedor_id, obra_id),
    constraint fk_fornecedor_obra_fornecedor
        foreign key (fornecedor_id) references fornecedor (id) on delete cascade,
    constraint fk_fornecedor_obra_obra
        foreign key (obra_id) references obra (id) on delete cascade
);

-- Mantém os fornecedores já cadastrados disponíveis em todas as obras atuais.
insert into fornecedor_obra (fornecedor_id, obra_id)
select f.id, o.id from fornecedor f cross join obra o;
