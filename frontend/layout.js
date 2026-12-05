/* SGO - layout comum das páginas internas */
(function () {
    const paginas = [
        ['painel', 'Painel', 'speedometer2'],
        ['diarias', 'Diárias', 'calendar2-check'],
        ['pagamentos', 'Pagamentos', 'cash-coin'],
        ['gastos', 'Gastos', 'receipt'],
        ['compras', 'Pedidos e Solicitação de Pagamento', 'cart3'],
        ['prestacoes', 'Prestação de contas', 'clipboard2-check'],
        ['ferramentas', 'Ferramentas', 'tools'],
        ['locacoes', 'Locação de ferramentas', 'box-seam'],
        ['obras', 'Obras', 'building'],
        ['fornecedores', 'Fornecedores', 'truck'],
        ['funcionarios', 'Funcionários', 'people'],
        ['usuarios', 'Usuários', 'person-gear'],
        ['configuracoes', 'Configurações', 'gear']
    ];
    const atual = document.body.dataset.page || 'painel';
    const link = ([chave, rotulo, icone]) => {
        const ativo = chave === atual ? ' active' : '';
        const atualAttr = chave === atual ? ' aria-current="page"' : '';
        const administracao = chave === 'usuarios' || chave === 'configuracoes';
        const admin = administracao ? ' data-somente-admin' : '';
        const permissao = administracao ? '' : ` data-permissao="${chave.toUpperCase()}"`;
        return `<a class="nav-link text-start${ativo}" href="${chave}.html"${admin}${permissao}${atualAttr}>`
            + `<i class="bi bi-${icone}" aria-hidden="true"></i><span>${rotulo}</span></a>`;
    };
    const linkCadastro = (pagina) => link(pagina).replace('<a ', '<a data-grupo="cadastros" ');

    const topo = document.getElementById('layout-topo');
    if (topo) {
        topo.innerHTML = `
<nav class="navbar navbar-dark bg-dark px-3 navbar-sgo">
    <a class="navbar-brand mb-0 h1 d-flex align-items-center gap-2" href="painel.html">
        <span class="brand-mark"><i class="bi bi-hammer"></i></span>
        <span>SGO</span>
    </a>
    <div class="d-flex align-items-center gap-3 text-white navbar-acoes">
        <label class="obra-seletor" for="obra-atual">
            <i class="bi bi-building" aria-hidden="true"></i>
            <select id="obra-atual" class="form-select form-select-sm" aria-label="Obra atual"></select>
        </label>
        <span class="small d-inline-flex align-items-center gap-1" id="usuario-info"></span>
        <button class="btn btn-outline-light btn-sm" id="btn-trocar-senha" title="Trocar senha">
            <i class="bi bi-key me-1"></i>Trocar senha
        </button>
        <button class="btn btn-outline-light btn-sm" id="btn-sair" title="Sair do sistema">
            <i class="bi bi-box-arrow-right me-1"></i>Sair
        </button>
    </div>
</nav>`;
    }

    const menu = document.getElementById('layout-menu');
    if (menu) {
        menu.innerHTML = `
<nav class="nav flex-column nav-pills gap-1" id="menu" aria-label="Menu principal">
    ${paginas.slice(0, 8).map(link).join('\n    ')}
    <div class="text-muted small text-uppercase px-2 mt-3 menu-grupo" id="menu-grupo-cadastros">Cadastros</div>
    ${paginas.slice(8).map(linkCadastro).join('\n    ')}
</nav>`;
    }

    const modais = document.getElementById('layout-modais');
    if (modais) {
        modais.innerHTML = `<div class="modal fade" id="modal-senha" tabindex="-1" aria-hidden="true">
    <div class="modal-dialog modal-dialog-centered">
        <div class="modal-content">
            <form id="form-senha">
                <div class="modal-header">
                    <h5 class="modal-title" id="senha-titulo">Trocar senha</h5>
                    <button type="button" class="btn-close" id="senha-fechar" data-bs-dismiss="modal"
                            aria-label="Fechar"></button>
                </div>
                <div class="modal-body">
                    <p class="small text-muted" id="senha-ajuda">
                        A senha deve ter ao menos 8 caracteres, com letras e números.
                    </p>
                    <div class="mb-3" id="senha-atual-campo">
                        <label class="form-label" for="senha-atual">Senha atual</label>
                        <input type="password" class="form-control" id="senha-atual" autocomplete="current-password">
                    </div>
                    <div class="mb-3">
                        <label class="form-label" for="nova-senha">Nova senha</label>
                        <input type="password" class="form-control" id="nova-senha" autocomplete="new-password" required>
                    </div>
                    <div class="mb-2">
                        <label class="form-label" for="confirmar-senha">Confirmar nova senha</label>
                        <input type="password" class="form-control" id="confirmar-senha" autocomplete="new-password" required>
                    </div>
                    <div id="senha-erro" class="alert alert-danger py-2 d-none small"></div>
                </div>
                <div class="modal-footer">
                    <button type="button" class="btn btn-outline-secondary" id="senha-cancelar"
                            data-bs-dismiss="modal">Cancelar</button>
                    <button type="submit" class="btn btn-primary">
                        <i class="bi bi-check2 me-1"></i>Salvar senha
                    </button>
                </div>
            </form>
        </div>
    </div>
</div>

<div class="modal fade" id="modal-usuario" tabindex="-1" aria-hidden="true">
    <div class="modal-dialog modal-lg modal-dialog-centered">
        <div class="modal-content">
            <form id="form-editar-usuario">
                <div class="modal-header">
                    <h5 class="modal-title">Editar usuário</h5>
                    <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="Fechar"></button>
                </div>
                <div class="modal-body">
                    <input type="hidden" id="edit-user-id">
                    <div class="row g-3">
                        <div class="col-md-6">
                            <label class="form-label" for="edit-user-nome">Nome</label>
                            <input class="form-control" id="edit-user-nome" data-campo="nome" required>
                        </div>
                        <div class="col-md-6">
                            <label class="form-label" for="edit-user-email">E-mail</label>
                            <input type="email" class="form-control" id="edit-user-email" data-campo="email" required>
                        </div>
                        <div class="col-md-4">
                            <label class="form-label">Acesso</label>
                            <div class="form-check form-switch mt-2">
                                <input class="form-check-input" type="checkbox" id="edit-user-admin">
                                <label class="form-check-label" for="edit-user-admin">Administrador</label>
                            </div>
                        </div>
                        <div class="col-md-8">
                            <label class="form-label" for="edit-user-obra">Obras liberadas</label>
                            <select class="form-select" id="edit-user-obra" multiple size="4"></select>
                        </div>
                        <div class="col-12">
                            <label class="form-label">Permissões de acesso</label>
                            <div class="row g-2" id="edit-user-permissoes"></div>
                            <div class="form-text">
                                Administrador tem acesso total. Para os demais, marque as telas permitidas.
                            </div>
                        </div>
                    </div>
                    <div class="alert alert-danger d-none mt-3 mb-0" id="edit-user-erro"></div>
                </div>
                <div class="modal-footer">
                    <button type="button" class="btn btn-outline-secondary" data-bs-dismiss="modal">Cancelar</button>
                    <button type="submit" class="btn btn-primary">
                        <i class="bi bi-check2 me-1"></i>Salvar alterações
                    </button>
                </div>
            </form>
        </div>
    </div>
</div>

<div class="modal fade" id="modal-diaria" tabindex="-1" aria-hidden="true">
    <div class="modal-dialog modal-lg modal-dialog-centered">
        <div class="modal-content">
            <form id="form-editar-diaria">
                <div class="modal-header">
                    <h5 class="modal-title">Editar diária</h5>
                    <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="Fechar"></button>
                </div>
                <div class="modal-body">
                    <input type="hidden" id="edit-diaria-id">
                    <div class="row g-3">
                        <div class="col-md-8">
                            <label class="form-label" for="edit-diaria-funcionario">Funcionário</label>
                            <select class="form-select" id="edit-diaria-funcionario" required></select>
                        </div>
                        <div class="col-md-4">
                            <label class="form-label" for="edit-diaria-data">Data</label>
                            <input type="date" class="form-control" id="edit-diaria-data" required>
                        </div>
                        <div class="col-md-6">
                            <label class="form-label" for="edit-diaria-valor">Valor</label>
                            <input type="text" inputmode="decimal" class="form-control" id="edit-diaria-valor"
                                   data-moeda placeholder="0,00" required>
                        </div>
                        <div class="col-md-6">
                            <label class="form-label" for="edit-diaria-adicional">Adicional</label>
                            <input type="text" inputmode="decimal" class="form-control" id="edit-diaria-adicional"
                                   data-moeda placeholder="0,00">
                        </div>
                        <div class="col-12">
                            <label class="form-label" for="edit-diaria-observacao">Observação</label>
                            <input type="text" class="form-control" id="edit-diaria-observacao" maxlength="300">
                        </div>
                    </div>
                </div>
                <div class="modal-footer">
                    <button type="button" class="btn btn-outline-secondary" data-bs-dismiss="modal">Cancelar</button>
                    <button type="submit" class="btn btn-primary">
                        <i class="bi bi-check2 me-1"></i>Salvar alterações
                    </button>
                </div>
            </form>
        </div>
    </div>
</div>

<div class="modal fade" id="modal-fechar-diarias" tabindex="-1" aria-hidden="true">
    <div class="modal-dialog modal-dialog-centered">
        <div class="modal-content">
            <form id="form-fechar">
                <div class="modal-header">
                    <h5 class="modal-title">Fechar diárias</h5>
                    <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="Fechar"></button>
                </div>
                <div class="modal-body">
                    <div class="row g-3">
                        <div class="col-12">
                            <label class="form-label" for="fechar-funcionario">Funcionário</label>
                            <select class="form-select" id="fechar-funcionario" required></select>
                        </div>
                        <div class="col-6">
                            <label class="form-label" for="fechar-inicio">Início</label>
                            <input type="date" class="form-control" id="fechar-inicio" required>
                        </div>
                        <div class="col-6">
                            <label class="form-label" for="fechar-fim">Fim</label>
                            <input type="date" class="form-control" id="fechar-fim" required>
                        </div>
                    </div>
                    <p class="form-text mb-0 mt-3">
                        O fechamento gera um pagamento pendente por funcionário com as diárias abertas do período.
                    </p>
                </div>
                <div class="modal-footer">
                    <button type="button" class="btn btn-outline-secondary" data-bs-dismiss="modal">Cancelar</button>
                    <button type="submit" class="btn btn-success">
                        <i class="bi bi-lock me-1"></i>Fechar diárias
                    </button>
                </div>
            </form>
        </div>
    </div>
</div>

<div class="modal fade" id="modal-categorias" tabindex="-1" aria-hidden="true">
    <div class="modal-dialog modal-dialog-centered">
        <div class="modal-content">
            <div class="modal-header">
                <h5 class="modal-title"><i class="bi bi-tags me-1"></i>Categorias de despesa</h5>
                <button type="button" class="btn-close" data-bs-dismiss="modal" aria-label="Fechar"></button>
            </div>
            <div class="modal-body">
                <p class="text-muted small">
                    Categorias personalizadas. As categorias fixas não podem ser alteradas.
                </p>
                <div id="lista-categorias" class="list-group list-group-flush"
                     style="max-height: 60vh; overflow-y: auto;"></div>
            </div>
            <div class="modal-footer">
                <button type="button" class="btn btn-sm btn-primary" id="btn-nova-categoria">
                    <i class="bi bi-plus-lg me-1"></i>Nova categoria
                </button>
                <button type="button" class="btn btn-sm btn-outline-secondary"
                        data-bs-dismiss="modal">Fechar</button>
            </div>
        </div>
    </div>
</div>

<div class="toast-container position-fixed bottom-0 end-0 p-3">
    <div id="toast" class="toast align-items-center text-bg-success border-0" role="status" aria-live="polite">
        <div class="d-flex">
            <div class="toast-body d-flex align-items-center gap-2">
                <i class="bi bi-check-circle-fill toast-icone" aria-hidden="true"></i>
                <span id="toast-texto"></span>
            </div>
            <button type="button" class="btn-close btn-close-white me-2 m-auto" data-bs-dismiss="toast"
                    aria-label="Fechar"></button>
        </div>
    </div>
</div>`;
    }
})();
