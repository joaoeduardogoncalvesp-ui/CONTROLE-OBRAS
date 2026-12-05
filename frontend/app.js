/* SGO - interface web (JS puro, consumindo a API REST) */

const $ = (seletor) => document.querySelector(seletor);
const $$ = (seletor) => Array.from(document.querySelectorAll(seletor));

const estado = {
    usuario: null,
    obras: [],
    todasObras: [],
    obraId: null,
    funcionarios: [],
    fornecedores: [],
    usuarios: [],
    categoriasDespesa: [],
    prestacaoId: null,
    pagina: 'painel',
    abaCompras: 'pedidos',
    abaDiarias: 'lancar',
    abaPrestacao: 'lista',
    paginas: {
        pagamentos: 0, gastos: 0, pedidos: 0, ordens: 0, prestacoes: 0,
        obras: 0, fornecedores: 0, funcionarios: 0, usuarios: 0, historico: 0
    },
    editando: { obra: null, fornecedor: null, funcionario: null, pedido: null, ordem: null,
        ferramenta: null, locacao: null, lancamento: null },
    prestacaoDetalhe: null,
    trocaSenhaObrigatoria: false
};

const moeda = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL' });
const fmt = (valor) => moeda.format(Number(valor || 0));
const dataBr = (iso) => (iso ? String(iso).split('-').reverse().join('/') : '—');
const dataIsoBr = (iso) => (iso ? dataBr(String(iso).split('T')[0]) : '—');
const isoLocal = (data) => {
    const local = new Date(data.getTime() - data.getTimezoneOffset() * 60000);
    return local.toISOString().slice(0, 10);
};
const hoje = () => isoLocal(new Date());
const esc = (texto) => String(texto ?? '')
    .replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;').replaceAll("'", '&#39;');

function exibirObra() {
    return (estado.todasObras || []).length > 1;
}

function nomeObra(id) {
    if (id === null || id === undefined || id === '') return '—';
    const obra = (estado.todasObras || []).find((item) => Number(item.id) === Number(id));
    return obra ? obra.nome : `Obra ${id}`;
}

function obraDoRegistro(registro) {
    if (!registro) return '—';
    if (registro.obra && registro.obra.nome) return registro.obra.nome;
    return nomeObra(registro.obraId ?? registro.obra?.id);
}

function cookie(nome) {
    const par = document.cookie.split('; ').find((item) => item.startsWith(nome + '='));
    return par ? decodeURIComponent(par.slice(nome.length + 1)) : null;
}

function somenteDigitos(valor) {
    return String(valor || '').replace(/\D/g, '');
}

function mascaraCpf(valor) {
    const d = somenteDigitos(valor).slice(0, 11);
    return d
        .replace(/(\d{3})(\d)/, '$1.$2')
        .replace(/(\d{3})(\d)/, '$1.$2')
        .replace(/(\d{3})(\d{1,2})$/, '$1-$2');
}

function mascaraCnpj(valor) {
    const d = somenteDigitos(valor).slice(0, 14);
    return d
        .replace(/(\d{2})(\d)/, '$1.$2')
        .replace(/(\d{3})(\d)/, '$1.$2')
        .replace(/(\d{3})(\d)/, '$1/$2')
        .replace(/(\d{4})(\d{1,2})$/, '$1-$2');
}

function mascaraDocumento(valor) {
    const d = somenteDigitos(valor);
    return d.length > 11 ? mascaraCnpj(d) : mascaraCpf(d);
}

function documentoComMascara(tipo, valor) {
    if (tipo === 'CNPJ') return mascaraCnpj(valor);
    if (tipo === 'CPF') return mascaraCpf(valor);
    return mascaraDocumento(valor);
}

function mascaraTelefone(valor) {
    const d = somenteDigitos(valor).slice(0, 11);
    if (d.length <= 10) {
        return d.replace(/(\d{2})(\d)/, '($1) $2')
            .replace(/(\d{4})(\d{1,4})$/, '$1-$2');
    }
    return d.replace(/(\d{2})(\d)/, '($1) $2')
        .replace(/(\d{5})(\d{1,4})$/, '$1-$2');
}

const MASCARAS = {
    cpf: mascaraCpf,
    cnpj: mascaraCnpj,
    documento: mascaraDocumento,
    telefone: mascaraTelefone
};

const ROTULOS_TIPO_PIX = {
    CPF: 'CPF',
    CNPJ: 'CNPJ',
    EMAIL: 'E-mail',
    TELEFONE: 'Telefone',
    ALEATORIA: 'Aleatória'
};

function rotuloTipoPix(tipo) {
    if (!tipo) return '—';
    return ROTULOS_TIPO_PIX[tipo] || tipo;
}

const ROTULOS_STATUS_PEDIDO = {
    ENVIADO: 'Enviado para Cotação',
    VIROU_ORDEM: 'Solicitação Pagamento Gerada',
    PEDIDO_FATURADO: 'Pedido Faturado',
    CANCELADO: 'Cancelado'
};

const ROTULOS_STATUS_ORDEM = {
    CRIADA: 'Criada',
    APROVADA: 'Enviada Para Pagamento',
    CANCELADA: 'Cancelada',
    PAGA: 'Paga'
};

function rotuloStatusPedido(status) {
    return ROTULOS_STATUS_PEDIDO[status] || status;
}

/** Aceita tanto os valores do enum quanto textos já traduzidos vindos da API. */
function pedidoCancelado(status) {
    const texto = String(status ?? '').normalize('NFD')
        .replace(/[\u0300-\u036f]/g, '').trim().toUpperCase();
    return texto === 'CANCELADO' || texto === 'CANCELADA' || texto === 'CANCELED'
        || texto.includes('CANCELAD');
}

function pedidoFaturado(status) {
    const texto = String(status ?? '').trim().toUpperCase();
    return texto === 'PEDIDO_FATURADO' || texto === 'FATURADO';
}

function pedidoVirouOrdem(status) {
    return String(status ?? '').trim().toUpperCase() === 'VIROU_ORDEM';
}

function pedidoEnviado(status) {
    return String(status ?? '').trim().toUpperCase() === 'ENVIADO';
}

function rotuloStatusOrdem(status) {
    return ROTULOS_STATUS_ORDEM[status] || status;
}

function ordemCancelada(status) {
    return String(status ?? '').normalize('NFD')
        .replace(/[\u0300-\u036f]/g, '').trim().toUpperCase().includes('CANCELAD');
}

const ROTULOS_CATEGORIA_DESPESA = {
    ALIMENTACAO: 'Alimentação',
    TRANSPORTE: 'Transporte',
    MATERIAL: 'Material',
    SERVICO: 'Serviço',
    OUTRO: 'Outro'
};

function rotuloCategoriaDespesa(categoria) {
    return ROTULOS_CATEGORIA_DESPESA[categoria] || categoria;
}

const ROTULOS_RECORRENCIA = {
    DIARIA: 'Diária',
    SEMANAL: 'Semanal',
    QUINZENAL: 'Quinzenal',
    MENSAL: 'Mensal'
};

const ROTULOS_CATEGORIA_GASTO = {
    DIARIA: 'Diária',
    COMPRA: 'Compra',
    ALIMENTACAO: 'Alimentação',
    TRANSPORTE: 'Transporte',
    MATERIAL: 'Material',
    SERVICO: 'Serviço',
    OUTRO: 'Outro',
    LOCACAO: 'Locação'
};

const ROTULOS_ORIGEM_GASTO = {
    PAGAMENTO: 'Pagamento',
    LANCAMENTO: 'Lançamento',
    LOCACAO: 'Locação'
};

function opcoesCategoriaDespesa() {
    const fixas = [
        ['ALIMENTACAO', 'Alimentação'],
        ['TRANSPORTE', 'Transporte'],
        ['MATERIAL', 'Material'],
        ['SERVICO', 'Serviço'],
        ['OUTRO', 'Outro']
    ];
    const customizadas = estado.categoriasDespesa
        .map((categoria) => `<option value="CUSTOM:${esc(categoria.nome)}">${esc(categoria.nome)}</option>`)
        .join('');
    const nova = podeGerenciarCategorias()
        ? '<option value="__NOVA__">+ Nova categoria</option>'
        : '';
    return fixas
        .map(([valor, rotulo]) => `<option value="${valor}">${rotulo}</option>`)
        .join('') + customizadas + nova;
}

async function recarregarCategorias() {
    estado.categoriasDespesa = await api('/categorias-despesa');
    const select = $('#lanc-categoria');
    if (select) {
        const valorAtual = select.value;
        select.innerHTML = opcoesCategoriaDespesa();
        if (Array.from(select.options).some((opcao) => opcao.value === valorAtual)) {
            select.value = valorAtual;
        }
    }
}

async function criarCategoriaDespesa(nome) {
    const nova = await api('/categorias-despesa', {
        method: 'POST',
        body: JSON.stringify({ nome })
    });
    await recarregarCategorias();
    renderCategorias();
    return nova;
}

function renderCategorias() {
    const lista = $('#lista-categorias');
    if (!lista) return;
    if (estado.categoriasDespesa.length === 0) {
        lista.innerHTML = '<p class="tabela-vazia mb-0">Nenhuma categoria personalizada.</p>';
        return;
    }
    lista.innerHTML = estado.categoriasDespesa.map((categoria) => `
        <div class="list-group-item d-flex justify-content-between align-items-center px-0">
          <span class="text-break me-2">${esc(categoria.nome)}</span>
          <span class="text-nowrap">
            <button type="button" class="btn btn-sm btn-outline-secondary"
                    data-editar-categoria="${categoria.id}">
                    <i class="bi bi-pencil-square me-1"></i>Editar</button>
            <button type="button" class="btn btn-sm btn-outline-danger"
                    data-excluir-categoria="${categoria.id}">
                    <i class="bi bi-trash me-1"></i>Remover</button>
          </span>
        </div>`).join('');
}

function abrirModalCategorias() {
    renderCategorias();
    bootstrap.Modal.getOrCreateInstance($('#modal-categorias')).show();
}

function numeroValor(origem) {
    let valor = origem;
    if (typeof origem === 'string' && origem.startsWith('#')) {
        valor = $(origem)?.value;
    }
    if (typeof valor === 'number') return Number.isFinite(valor) ? valor : null;
    if (valor === null || valor === undefined) return null;
    valor = String(valor).trim();
    if (!valor) return null;
    if (valor.includes(',')) {
        valor = valor.replace(/\./g, '').replace(',', '.');
    } else if (/^\d{1,3}(\.\d{3})+$/.test(valor)) {
        valor = valor.replace(/\./g, '');
    } else {
        const partes = valor.split('.');
        if (partes.length > 2) {
            valor = partes.slice(0, -1).join('') + '.' + partes.at(-1);
        }
    }
    const numero = Number(valor);
    return Number.isFinite(numero) ? numero : null;
}

function formatarValorInput(valor) {
    const numero = numeroValor(valor);
    if (numero === null) return '';
    return numero.toLocaleString('pt-BR', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

function mascaraMoeda(valor) {
    const digitos = String(valor ?? '').replace(/\D/g, '');
    if (!digitos) return '';
    const numero = Number(digitos) / 100;
    return numero.toLocaleString('pt-BR', {
        minimumFractionDigits: 2,
        maximumFractionDigits: 2
    });
}

document.addEventListener('input', (evento) => {
    if ('moeda' in evento.target.dataset) {
        evento.target.value = mascaraMoeda(evento.target.value);
        return;
    }
    const tipo = evento.target.dataset.mascara;
    if (tipo && MASCARAS[tipo]) {
        evento.target.value = MASCARAS[tipo](evento.target.value);
    }
});

document.addEventListener('blur', (evento) => {
    if ('moeda' in evento.target.dataset) {
        evento.target.value = formatarValorInput(evento.target.value);
    }
}, true);

document.addEventListener('focusin', (evento) => {
    if ('moeda' in evento.target.dataset) {
        const campo = evento.target;
        setTimeout(() => campo.select(), 0);
    }
});

function escolherArquivo(camera, aoEscolher) {
    const entrada = document.createElement('input');
    entrada.type = 'file';
    entrada.style.display = 'none';
    if (camera) {
        entrada.accept = 'image/*';
        entrada.capture = 'environment';
    } else {
        entrada.accept = '.jpg,.jpeg,.png,.pdf';
    }
    const limpar = () => entrada.remove();
    entrada.addEventListener('change', () => {
        const arquivo = entrada.files[0];
        limpar();
        if (arquivo) {
            aoEscolher(arquivo);
        }
    });
    entrada.addEventListener('cancel', limpar);
    document.body.appendChild(entrada);
    entrada.click();
}

/* ---------------------------------------------------------------- API ---- */

function redirecionarLogin() {
    if ($('#tela-login')) {
        $('#app')?.classList.add('d-none');
        $('#tela-login').classList.remove('d-none');
    } else {
        window.location.href = 'index.html';
    }
}

async function api(caminho, opcoes = {}) {
    const headers = Object.assign({}, opcoes.headers || {});
    const metodo = (opcoes.method || 'GET').toUpperCase();
    if (!['GET', 'HEAD', 'OPTIONS'].includes(metodo)) {
        const csrf = cookie('SGO_CSRF');
        if (csrf) {
            headers['X-CSRF-Token'] = csrf;
        }
    }
    if (opcoes.body && !(opcoes.body instanceof FormData)) {
        headers['Content-Type'] = 'application/json';
    }
    const resposta = await fetch('/api' + caminho, Object.assign({}, opcoes, { headers }));
    if (resposta.status === 401) {
        estado.usuario = null;
        redirecionarLogin();
        throw new Error('sessão expirada. Entre novamente.');
    }
    const texto = await resposta.text();
    let corpo = null;
    if (texto) {
        try {
            corpo = JSON.parse(texto);
        } catch {
            corpo = texto;
        }
    }
    if (!resposta.ok) {
        const falha = new Error((corpo && corpo.mensagem) || 'Falha na operação');
        falha.status = resposta.status;
        falha.campos = corpo && corpo.campos ? corpo.campos : null;
        throw falha;
    }
    return corpo;
}

async function apiPagina(caminho) {
    const resposta = await fetch('/api' + caminho);
    if (resposta.status === 401) {
        estado.usuario = null;
        redirecionarLogin();
        throw new Error('sessão expirada. Entre novamente.');
    }
    const texto = await resposta.text();
    let corpo = null;
    if (texto) {
        try {
            corpo = JSON.parse(texto);
        } catch {
            corpo = texto;
        }
    }
    if (!resposta.ok) {
        throw new Error((corpo && corpo.mensagem) || 'Falha ao carregar a lista');
    }
    const itens = Array.isArray(corpo) ? corpo : (corpo && Array.isArray(corpo.itens) ? corpo.itens : []);
    const total = Number(resposta.headers.get('X-Total-Count') ?? itens.length);
    const totalValor = resposta.headers.get('X-Total-Valor');
    return { itens, total, totalValor: totalValor === null ? null : Number(totalValor), corpo };
}

async function prepararArquivo(arquivo) {
    if (!arquivo || !arquivo.type || !arquivo.type.startsWith('image/')) {
        return arquivo;
    }
    try {
        const bitmap = await createImageBitmap(arquivo);
        const limite = 1600;
        const escala = Math.min(1, limite / Math.max(bitmap.width, bitmap.height));
        const largura = Math.max(1, Math.round(bitmap.width * escala));
        const altura = Math.max(1, Math.round(bitmap.height * escala));
        const canvas = document.createElement('canvas');
        canvas.width = largura;
        canvas.height = altura;
        canvas.getContext('2d').drawImage(bitmap, 0, 0, largura, altura);
        const blob = await new Promise((resolver) => canvas.toBlob(resolver, 'image/jpeg', 0.8));
        if (!blob) return arquivo;
        const nome = String(arquivo.name || 'foto').replace(/\.[^.]+$/, '') + '.jpg';
        return new File([blob], nome, { type: 'image/jpeg' });
    } catch {
        return arquivo;
    }
}

async function enviarArquivo(caminho, arquivo) {
    const otimizado = await prepararArquivo(arquivo);
    const dados = new FormData();
    dados.append('arquivo', otimizado);
    return api(caminho, { method: 'POST', body: dados });
}

async function abrirPdf(caminho) {
    const resposta = await fetch('/api' + caminho);
    if (!resposta.ok) {
        notificar('Não foi possível gerar o PDF', 'danger');
        return;
    }
    const blob = await resposta.blob();
    window.open(URL.createObjectURL(blob), '_blank');
}

async function baixarArquivo(caminho, nome, mensagem = 'Download gerado.') {
    const resposta = await fetch('/api' + caminho);
    if (!resposta.ok) {
        let aviso = 'Não foi possível gerar o arquivo';
        try {
            const corpo = await resposta.json();
            if (corpo && corpo.mensagem) aviso = corpo.mensagem;
        } catch { /* resposta sem JSON */ }
        notificar(aviso, 'danger');
        return;
    }
    const blob = await resposta.blob();
    const link = document.createElement('a');
    link.href = URL.createObjectURL(blob);
    link.download = nome;
    link.click();
    URL.revokeObjectURL(link.href);
    notificar(mensagem);
}

/* ------------------------------------------------------------ feedback --- */

const ICONES_TOAST = {
    success: 'check-circle-fill',
    warning: 'exclamation-triangle-fill',
    danger: 'x-circle-fill',
    info: 'info-circle-fill'
};

function notificar(mensagem, tipo = 'success') {
    const elemento = $('#toast');
    if (!elemento) return;
    elemento.className = `toast align-items-center text-bg-${tipo} border-0`;
    const icone = elemento.querySelector('.toast-icone');
    if (icone) {
        icone.className = `bi bi-${ICONES_TOAST[tipo] || ICONES_TOAST.info} toast-icone`;
    }
    $('#toast-texto').textContent = mensagem;
    bootstrap.Toast.getOrCreateInstance(elemento, { delay: 4000 }).show();
}

function limparCamposInvalidos() {
    $$('.campo-invalido').forEach((elemento) => elemento.classList.remove('campo-invalido'));
}

function erro(exception) {
    limparCamposInvalidos();
    let mensagem = exception.message || 'Erro inesperado';
    if (exception.campos) {
        const mensagens = Object.values(exception.campos).filter(Boolean);
        if (mensagens.length) {
            mensagem = mensagens.join(' ');
        }
        Object.keys(exception.campos).forEach((campo) => {
            const entrada = document.querySelector(`[data-campo="${campo}"]`) || document.getElementById(campo);
            if (entrada) {
                entrada.classList.add('campo-invalido');
            }
        });
    }
    notificar(mensagem, 'danger');
}

function vazio(colunas, texto = 'Nenhum registro encontrado.') {
    return `<tr><td colspan="${colunas}" class="tabela-vazia">${texto}</td></tr>`;
}

function renderPaginacao(seletor, chave, total, tamanho = 20) {
    const elemento = $(seletor);
    if (!elemento) return;
    const paginas = Math.max(1, Math.ceil(Number(total || 0) / tamanho));
    const atual = Math.min(estado.paginas[chave] || 0, paginas - 1);
    estado.paginas[chave] = atual;
    if (paginas <= 1) {
        elemento.innerHTML = '';
        return;
    }
    elemento.innerHTML = `
        <nav class="paginacao" aria-label="Paginação">
          <ul class="pagination pagination-sm justify-content-center mb-0">
            <li class="page-item ${atual === 0 ? 'disabled' : ''}">
              <button class="page-link" data-lista="${chave}" data-pagina="${atual - 1}">Anterior</button>
            </li>
            <li class="page-item disabled"><span class="page-link">${atual + 1} de ${paginas}</span></li>
            <li class="page-item ${atual >= paginas - 1 ? 'disabled' : ''}">
              <button class="page-link" data-lista="${chave}" data-pagina="${atual + 1}">Próxima</button>
            </li>
          </ul>
        </nav>`;
}

const RECARREGADORES = {
    pagamentos: () => carregarPagamentos(),
    gastos: () => carregarGastos(),
    pedidos: () => carregarCompras(),
    ordens: () => carregarCompras(),
    prestacoes: () => carregarPrestacoes(),
    obras: () => carregarObras(),
    fornecedores: () => carregarFornecedores(),
    funcionarios: () => carregarFuncionarios(),
    usuarios: () => carregarUsuarios(),
    historico: () => carregarHistorico()
};

document.addEventListener('click', (evento) => {
    const botao = evento.target.closest('[data-lista]');
    if (!botao) return;
    const chave = botao.dataset.lista;
    estado.paginas[chave] = Number(botao.dataset.pagina);
    const recarregar = RECARREGADORES[chave];
    if (recarregar) {
        recarregar().catch(erro);
    }
});

/* ------------------------------------------------------------- sessão ---- */

const PERMISSOES = [
    ['PAINEL', 'Painel'],
    ['DIARIAS', 'Diárias'],
    ['PAGAMENTOS', 'Pagamentos'],
    ['GASTOS', 'Gastos'],
    ['COMPRAS', 'Pedidos e Solicitação de Pagamento'],
    ['PRESTACOES', 'Prestação de contas'],
    ['FERRAMENTAS', 'Ferramentas'],
    ['LOCACOES', 'Locação de ferramentas'],
    ['OBRAS', 'Obras'],
    ['FORNECEDORES', 'Fornecedores'],
    ['FUNCIONARIOS', 'Funcionários']
];

const PAGINA_POR_PERMISSAO = {
    PAINEL: 'painel.html',
    DIARIAS: 'diarias.html',
    PAGAMENTOS: 'pagamentos.html',
    GASTOS: 'gastos.html',
    COMPRAS: 'compras.html',
    PRESTACOES: 'prestacoes.html',
    FERRAMENTAS: 'ferramentas.html',
    LOCACOES: 'locacoes.html',
    OBRAS: 'obras.html',
    FORNECEDORES: 'fornecedores.html',
    FUNCIONARIOS: 'funcionarios.html'
};

const PERMISSAO_POR_PAGINA = Object.fromEntries(
    Object.entries(PAGINA_POR_PERMISSAO).map(([permissao, pagina]) => [
        pagina.replace('.html', ''), permissao
    ])
);

function permissoesDoUsuario(usuario = estado.usuario) {
    if (!usuario) return [];
    if (usuario.perfil === 'ADMIN') return PERMISSOES.map(([chave]) => chave);
    return usuario.permissoes || [];
}

function temPermissao(permissao) {
    return permissoesDoUsuario().includes(permissao);
}

function rotuloPerfil(perfil) {
    return perfil === 'ADMIN' ? 'Administrador' : 'Usuário';
}

function rotuloPermissao(chave) {
    return PERMISSOES.find(([valor]) => valor === chave)?.[1] || chave;
}

function paginaInicial(usuario = estado.usuario) {
    if (!usuario || usuario.perfil === 'ADMIN') return 'painel.html';
    const permissao = permissoesDoUsuario(usuario)
        .find((chave) => PAGINA_POR_PERMISSAO[chave]);
    return permissao ? PAGINA_POR_PERMISSAO[permissao] : 'painel.html';
}

function podeAdministrar() {
    return estado.usuario && estado.usuario.perfil === 'ADMIN';
}

function podeGerenciar(permissao) {
    return podeAdministrar()
        || (estado.usuario?.perfil === 'USUARIO' && temPermissao(permissao));
}

function podeVerPix() {
    if (!estado.usuario) return false;
    return podeAdministrar() || estado.usuario.perfil === 'FINANCEIRO'
        || (estado.usuario.perfil === 'USUARIO' && temPermissao('PAGAMENTOS'));
}

function podeFecharDiarias() {
    if (!estado.usuario) return false;
    return podeAdministrar() || estado.usuario.perfil === 'FINANCEIRO'
        || (estado.usuario.perfil === 'USUARIO' && temPermissao('DIARIAS'));
}

function podeGerenciarCategorias() {
    if (!estado.usuario) return false;
    return podeAdministrar() || ['FINANCEIRO', 'GESTOR'].includes(estado.usuario.perfil)
        || (estado.usuario.perfil === 'USUARIO' && temPermissao('PRESTACOES'));
}

function abrirModalSenha(obrigatoria) {
    estado.trocaSenhaObrigatoria = !!obrigatoria;
    $('#senha-titulo').textContent = obrigatoria ? 'Troca de senha obrigatória' : 'Trocar senha';
    $('#senha-ajuda').textContent = obrigatoria
        ? 'Este é seu primeiro acesso ou sua senha foi redefinida. Defina uma nova senha com ao menos 8 caracteres, letras e números.'
        : 'A senha deve ter ao menos 8 caracteres, com letras e números.';
    $('#senha-atual-campo').classList.toggle('d-none', !!obrigatoria);
    $('#senha-fechar').classList.toggle('d-none', !!obrigatoria);
    $('#senha-cancelar').classList.toggle('d-none', !!obrigatoria);
    $('#senha-atual').value = '';
    $('#nova-senha').value = '';
    $('#confirmar-senha').value = '';
    $('#senha-erro').classList.add('d-none');
    const elemento = $('#modal-senha');
    const existente = bootstrap.Modal.getInstance(elemento);
    if (existente) existente.dispose();
    const modal = new bootstrap.Modal(elemento, {
        backdrop: obrigatoria ? 'static' : true,
        keyboard: !obrigatoria
    });
    modal.show();
}

$('#form-login')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    $('#login-erro').classList.add('d-none');
    try {
        const sessao = await api('/auth/login', {
            method: 'POST',
            body: JSON.stringify({
                email: $('#login-email').value.trim(),
                senha: $('#login-senha').value
            })
        });
        estado.usuario = sessao;
        window.location.href = paginaInicial(sessao);
    } catch (e) {
        $('#login-erro').textContent = e.message;
        $('#login-erro').classList.remove('d-none');
    }
});

$('#btn-sair')?.addEventListener('click', async () => {
    try {
        await api('/auth/logout', { method: 'POST' });
    } catch {
        /* a sessão já pode ter expirado */
    }
    estado.usuario = null;
    window.location.href = 'index.html';
});

$('#btn-trocar-senha')?.addEventListener('click', () => abrirModalSenha(false));

$('#form-senha')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    const nova = $('#nova-senha').value;
    const confirmacao = $('#confirmar-senha').value;
    const caixa = $('#senha-erro');
    caixa.classList.add('d-none');
    if (nova.length < 8 || !/[A-Za-z]/.test(nova) || !/\d/.test(nova)) {
        caixa.textContent = 'A senha deve ter ao menos 8 caracteres, com letras e números.';
        caixa.classList.remove('d-none');
        return;
    }
    if (nova !== confirmacao) {
        caixa.textContent = 'A confirmação da senha não confere.';
        caixa.classList.remove('d-none');
        return;
    }
    try {
        await api('/auth/trocar-senha', {
            method: 'POST',
            body: JSON.stringify({
                senhaAtual: $('#senha-atual').value,
                novaSenha: nova,
                confirmacao
            })
        });
        bootstrap.Modal.getOrCreateInstance($('#modal-senha')).hide();
        estado.usuario.deveTrocarSenha = false;
        if (estado.trocaSenhaObrigatoria) {
            estado.trocaSenhaObrigatoria = false;
            notificar('Senha alterada. Bem-vindo(a)!');
            await iniciar();
        } else {
            notificar('Senha alterada com sucesso.');
        }
    } catch (e) {
        caixa.textContent = e.message;
        caixa.classList.remove('d-none');
    }
});

async function iniciar() {
    estado.pagina = document.body.dataset.page || 'painel';
    const info = $('#usuario-info');
    if (info) {
        info.innerHTML = `<i class="bi bi-person-circle" aria-hidden="true"></i>`
            + `<span>${esc(estado.usuario.nome)} (${esc(rotuloPerfil(estado.usuario.perfil))})</span>`;
    }
    $('#tela-login')?.classList.add('d-none');
    $('#app')?.classList.remove('d-none');
    if (!aplicarPermissoes()) return;

    if (estado.usuario.deveTrocarSenha) {
        abrirModalSenha(true);
        return;
    }

    estado.todasObras = await api('/obras?tamanho=100');
    estado.obras = estado.todasObras;
    montarSeletorObras();
    await sincronizarObra(false);
    await carregarBase();
    carregarPagina(estado.pagina).catch(erro);
}

function aplicarPermissoes() {
    $$('[data-somente-admin]').forEach((elemento) => {
        elemento.classList.toggle('d-none', !podeAdministrar());
    });
    $$('[data-permissao]').forEach((elemento) => {
        elemento.classList.toggle('d-none', !temPermissao(elemento.dataset.permissao));
    });
    const cadastros = $$('[data-grupo="cadastros"]');
    const grupoCadastros = $('#menu-grupo-cadastros');
    if (grupoCadastros) {
        grupoCadastros.classList.toggle('d-none',
            cadastros.length > 0 && cadastros.every((elemento) => elemento.classList.contains('d-none')));
    }
    const marca = document.querySelector('.navbar-brand');
    if (marca) marca.setAttribute('href', paginaInicial());

    const administracao = estado.pagina === 'usuarios' || estado.pagina === 'configuracoes';
    if (administracao && !podeAdministrar()) {
        return mostrarAcessoNegado();
    }
    const permissao = PERMISSAO_POR_PAGINA[estado.pagina];
    if (permissao && !temPermissao(permissao)) {
        return mostrarAcessoNegado();
    }

    $('#btn-abrir-fechar-diarias')?.classList.toggle('d-none', !podeFecharDiarias());
    return true;
}

function mostrarAcessoNegado() {
    const conteudo = $('#conteudo');
    const semTelas = !podeAdministrar() && permissoesDoUsuario().length === 0;
    if (conteudo) {
        conteudo.innerHTML = `
            <div class="alert alert-danger border-0 shadow-sm d-flex gap-3 align-items-start" role="alert">
                <i class="bi bi-shield-lock-fill fs-2" aria-hidden="true"></i>
                <div>
                    <h1 class="h5 mb-2">Usuário Não Tem Permissão de Acesso</h1>
                    <p class="mb-2">
                        Você não tem permissão para acessar esta página.
                        Fale com o administrador para liberar o acesso.
                    </p>
                    ${semTelas
                        ? '<span class="small">Nenhuma tela foi liberada para este usuário. Use o botão Sair no topo.</span>'
                        : `<a class="btn btn-sm btn-outline-danger" href="${paginaInicial()}">
                               <i class="bi bi-arrow-left me-1"></i>Ir para uma página permitida
                           </a>`}
                </div>
            </div>`;
    }
    return false;
}

function montarSeletorObras() {
    if (!estado.obras.length) {
        estado.obraId = null;
        $('#obra-atual').innerHTML = '<option value="">Nenhuma obra cadastrada</option>';
        return;
    }
    const atual = estado.usuario.obraAtual;
    const selecionadaValida = estado.obraId && estado.obras.some((obra) => obra.id === estado.obraId);
    if (!selecionadaValida && atual && estado.obras.some((obra) => obra.id === atual)) {
        estado.obraId = atual;
    } else if (!selecionadaValida) {
        estado.obraId = estado.obras[0].id;
    }
    $('#obra-atual').innerHTML = estado.obras
        .map((obra) => `<option value="${obra.id}" ${obra.id === estado.obraId ? 'selected' : ''}>${esc(obra.nome)}</option>`)
        .join('');
}

async function sincronizarObra(avisar) {
    if (!estado.obraId) return;
    try {
        const sessao = await api('/auth/obra', {
            method: 'POST',
            body: JSON.stringify({ obraId: estado.obraId })
        });
        estado.usuario = sessao;
        if (avisar) notificar('Obra selecionada.');
    } catch (e) {
        if (avisar) erro(e);
    }
}

$('#obra-atual')?.addEventListener('change', async (evento) => {
    estado.obraId = Number(evento.target.value);
    estado.prestacaoId = null;
    Object.keys(estado.paginas).forEach((chave) => { estado.paginas[chave] = 0; });
    limparEdicoesDaPagina();
    try {
        await sincronizarObra(true);
        await carregarBase();
        carregarPagina(estado.pagina).catch(erro);
    } catch (e) {
        erro(e);
    }
});

function limparEdicoesDaPagina() {
    Object.keys(estado.editando).forEach((chave) => { estado.editando[chave] = null; });
    estado.prestacaoDetalhe = null;
    switch (estado.pagina) {
        case 'compras':
            limparFormPedido();
            limparFormOrdem();
            break;
        case 'ferramentas':
            limparFormFerramenta();
            break;
        case 'locacoes':
            limparFormLocacao();
            break;
        case 'obras':
            limparFormObra();
            break;
        case 'funcionarios':
            limparFormFuncionario();
            break;
        case 'fornecedores':
            limparFormFornecedor();
            break;
        case 'prestacoes':
            if ($('#prestacao-titulo')) $('#prestacao-titulo').value = '';
            if ($('#prestacao-data')) $('#prestacao-data').value = hoje();
            if ($('#prestacao-valor')) $('#prestacao-valor').value = '';
            break;
        default:
            break;
    }
}

$('#menu')?.addEventListener('click', (evento) => {
    const botao = evento.target.closest('[data-page]');
    if (botao) {
        mostrarPagina(botao.dataset.page);
    }
});

function mostrarPagina(nome) {
    window.location.href = `${nome}.html`;
}

async function carregarPagina(nome) {
    switch (nome) {
        case 'painel': return carregarPainel();
        case 'diarias': return carregarDiarias();
        case 'pagamentos': return carregarPagamentos();
        case 'gastos': return carregarGastos();
        case 'compras': return carregarCompras();
        case 'prestacoes': return carregarPrestacoes();
        case 'ferramentas': return carregarFerramentas();
        case 'locacoes': return carregarLocacoes();
        case 'obras': return carregarObras();
        case 'fornecedores': return carregarFornecedores();
        case 'funcionarios': return carregarFuncionarios();
        case 'usuarios': return carregarUsuarios();
        case 'configuracoes': return carregarConfiguracoes();
    }
}

/* --------------------------------------------------------- dados base ---- */

async function carregarBase() {
    estado.funcionarios = estado.obraId
        ? await api(`/obras/${estado.obraId}/funcionarios?ativos=true&tamanho=100`)
        : [];
    const parametrosFornecedores = new URLSearchParams({ tamanho: '100' });
    if (estado.obraId) parametrosFornecedores.set('obraId', estado.obraId);
    estado.fornecedores = await api(`/fornecedores?${parametrosFornecedores}`);
    estado.categoriasDespesa = await api('/categorias-despesa');

    const opcoesFuncionarios = estado.funcionarios
        .map((f) => `<option value="${f.id}">${esc(f.nome)} — ${fmt(f.valorDiaria)}</option>`).join('');

    const lancamento = $('#diaria-funcionario');
    if (lancamento) {
        const selecionado = lancamento.value;
        lancamento.innerHTML = `<option value="">Selecionar funcionário</option>`
            + `<option value="todos">Todos os funcionários</option>${opcoesFuncionarios}`;
        if (selecionado && Array.from(lancamento.options).some((o) => o.value === selecionado)) {
            lancamento.value = selecionado;
        } else {
            lancamento.selectedIndex = 0;
        }
    }

    const edicao = $('#edit-diaria-funcionario');
    if (edicao) {
        const selecionado = edicao.value;
        edicao.innerHTML = opcoesFuncionarios || '<option value="">Sem funcionários</option>';
        if (selecionado && Array.from(edicao.options).some((o) => o.value === selecionado)) {
            edicao.value = selecionado;
        }
    }

    const abertas = $('#abertas-funcionario');
    if (abertas) {
        const funcionarioAbertas = abertas.value;
        abertas.innerHTML = `<option value="">Todos</option>${opcoesFuncionarios}`;
        if (funcionarioAbertas) {
            abertas.value = funcionarioAbertas;
        }
    }

    ['#fechar-funcionario', '#historico-funcionario'].forEach((seletor) => {
        const elemento = $(seletor);
        if (!elemento) return;
        const selecionado = elemento.value;
        elemento.innerHTML = `<option value="todos">Todos os funcionários</option>${opcoesFuncionarios}`;
        const temPlaceholder = seletor === '#historico-funcionario';
        if (temPlaceholder) {
            elemento.insertAdjacentHTML('afterbegin', '<option value="">Selecionar funcionário</option>');
        }
        if (selecionado && Array.from(elemento.options).some((o) => o.value === selecionado)) {
            elemento.value = selecionado;
        } else if (temPlaceholder) {
            elemento.selectedIndex = 0;
        } else if (elemento.options.length > 1) {
            elemento.selectedIndex = 1;
        }
    });

    const opcoesFornecedores = estado.fornecedores
        .map((f) => `<option value="${f.id}">${esc(f.nome)} (${esc(f.documento)})</option>`).join('');
    ['#pedido-fornecedor', '#ordem-fornecedor', '#locacao-fornecedor'].forEach((seletor) => {
        const elemento = $(seletor);
        if (elemento) {
            const selecionado = elemento.value;
            elemento.innerHTML = opcoesFornecedores || '<option value="">Sem fornecedores</option>';
            if (selecionado && Array.from(elemento.options).some((o) => o.value === selecionado)) {
                elemento.value = selecionado;
            }
        }
    });
    atualizarDadosFornecedor();
    const solicitante = $('#pedido-solicitante-nome');
    if (solicitante && !solicitante.value && !estado.editando.pedido) {
        solicitante.value = estado.usuario ? estado.usuario.nome : '';
    }

    const opcoesObras = estado.todasObras
        .map((obra) => `<option value="${obra.id}">${esc(obra.nome)}</option>`).join('');
    const userObra = $('#user-obra');
    if (userObra) {
        const selecionadas = Array.from(userObra.selectedOptions).map((opcao) => opcao.value);
        userObra.innerHTML = opcoesObras;
        const alvo = selecionadas.length > 0
            ? selecionadas
            : (estado.obraId ? [String(estado.obraId)] : []);
        Array.from(userObra.options).forEach((opcao) => {
            opcao.selected = alvo.includes(opcao.value);
        });
    }
    const editUserObra = $('#edit-user-obra');
    if (editUserObra) editUserObra.innerHTML = opcoesObras;
    const fornObra = $('#forn-obra');
    if (fornObra) {
        const selecionadas = Array.from(fornObra.selectedOptions).map((opcao) => opcao.value);
        fornObra.innerHTML = opcoesObras;
        const alvo = selecionadas.length > 0
            ? selecionadas
            : (estado.obraId ? [String(estado.obraId)] : []);
        Array.from(fornObra.options).forEach((opcao) => {
            opcao.selected = alvo.includes(opcao.value);
        });
    }
}

/* -------------------------------------------------------------- painel --- */

async function carregarPainel() {
    if (!estado.obraId) {
        $('#painel-gastos').textContent = fmt(0);
        $('#painel-pendentes').textContent = '0';
        $('#painel-pendente-valor').textContent = fmt(0);
        $('#painel-lista').innerHTML = '<p class="tabela-vazia mb-0">Selecione ou cadastre uma obra.</p>';
        return;
    }
    const podeGastos = temPermissao('GASTOS');
    const podePagamentos = temPermissao('PAGAMENTOS');
    const gastos = podeGastos
        ? await api(`/gastos?obraId=${estado.obraId}&tamanho=100`)
        : { total: 0 };
    const pendentes = podePagamentos
        ? await apiPagina(`/pagamentos?obraId=${estado.obraId}&status=PENDENTE&tamanho=100`)
        : { itens: [], total: 0 };
    const totalPendente = pendentes.itens.reduce((soma, p) => soma + Number(p.valor), 0);

    $('#painel-gastos').textContent = podeGastos ? fmt(gastos.total) : '—';
    $('#painel-pendentes').textContent = podePagamentos ? pendentes.total : '—';
    $('#painel-pendente-valor').textContent = podePagamentos ? fmt(totalPendente) : '—';

    if (!podePagamentos) {
        $('#painel-lista').innerHTML = '<p class="tabela-vazia mb-0">Sem permissão para consultar pagamentos.</p>';
        return;
    }
    const mostrarObra = exibirObra();
    $('#painel-lista').innerHTML = pendentes.itens.length === 0
        ? '<p class="tabela-vazia mb-0">Nenhum pagamento pendente.</p>'
        : `<table class="table table-sm">
             <thead><tr>${mostrarObra ? '<th>Obra</th>' : ''}<th>Favorecido</th><th>Tipo</th><th>Valor</th><th>Período</th></tr></thead>
             <tbody>${pendentes.itens.map((p) => `
                <tr>
                  ${mostrarObra ? `<td>${esc(obraDoRegistro(p))}</td>` : ''}
                  <td>${esc(p.favorecido)}</td>
                  <td>${p.tipo === 'DIARIA' ? 'Diária' : 'Solicitação de pagamento'}</td>
                  <td>${fmt(p.valor)}</td>
                  <td>${dataBr(p.periodoInicio)} a ${dataBr(p.periodoFim)}</td>
                </tr>`).join('')}</tbody>
           </table>`;
}

/* ------------------------------------------------------------- diárias --- */

async function carregarDiarias() {
    $('#diaria-data').value = hoje();
    $('#diaria-data').max = hoje();
    $('#fechar-fim').value = hoje();
    $('#fechar-inicio').value = hoje();
    if (!$('#historico-inicio').value) {
        const inicio = new Date();
        inicio.setDate(inicio.getDate() - 30);
        $('#historico-inicio').value = isoLocal(inicio);
    }
    if (!$('#historico-fim').value) {
        $('#historico-fim').value = hoje();
    }
    if (estado.abaDiarias === 'historico') {
        if ($('#historico-inicio').value && $('#historico-fim').value
                && $('#historico-funcionario').value) {
            await carregarHistorico();
        }
    } else {
        await carregarDiariasAbertas();
    }
}

async function carregarDiariasAbertas() {
    const funcionarioId = Number($('#abertas-funcionario').value);
    if (!estado.obraId) {
        $('#diarias-abertas').innerHTML = '<p class="tabela-vazia mb-0">Selecione uma obra.</p>';
        return;
    }
    const diarias = funcionarioId
        ? await api(`/funcionarios/${funcionarioId}/diarias/abertas`)
        : await api(`/diarias/abertas?obraId=${estado.obraId}`);
    if (diarias.length === 0) {
        $('#diarias-abertas').innerHTML = '<p class="tabela-vazia mb-0">Nenhuma diária aberta.</p>';
        return;
    }
    const mostrarFuncionario = !funcionarioId;
    const mostrarObra = exibirObra();
    const total = diarias.reduce((soma, d) => soma + Number(d.valor) + Number(d.adicional), 0);
    $('#diarias-abertas').innerHTML = `
        <table class="table table-sm">
          <thead><tr>${mostrarFuncionario ? '<th>Funcionário</th>' : ''}${mostrarObra ? '<th>Obra</th>' : ''}<th>Data</th><th>Valor</th><th>Adicional</th><th>Observação</th><th class="text-end">Ações</th></tr></thead>
          <tbody>${diarias.map((d) => `
            <tr>
              ${mostrarFuncionario ? `<td>${esc(d.funcionario.nome)}</td>` : ''}
              ${mostrarObra ? `<td>${esc(obraDoRegistro(d))}</td>` : ''}
              <td>${dataBr(d.data)}</td>
              <td>${fmt(d.valor)}</td>
              <td>${fmt(d.adicional)}</td>
              <td>${esc(d.observacao || '')}</td>
              <td class="text-end">${podeAdministrar()
                    ? `<button class="btn btn-sm btn-outline-secondary me-1" data-editar-diaria="${d.id}"
                              title="Editar diária"
                              data-funcionario="${d.funcionario.id}" data-funcionario-nome="${esc(d.funcionario.nome)}"
                              data-data="${d.data}" data-valor="${d.valor}" data-adicional="${d.adicional}"
                              data-obs="${esc(d.observacao || '')}"><i class="bi bi-pencil-square me-1"></i>Editar</button>
                       <button class="btn btn-sm btn-outline-danger" data-excluir-diaria="${d.id}">
                         <i class="bi bi-trash me-1"></i>Excluir</button>`
                    : ''}</td>
            </tr>`).join('')}
          </tbody>
          <tfoot><tr><th colspan="${(mostrarFuncionario ? 5 : 4) + (mostrarObra ? 1 : 0)}" class="text-end">Total</th><th colspan="1">${fmt(total)}</th></tr></tfoot>
        </table>`;
}

async function carregarHistorico() {
    const selecionado = $('#historico-funcionario').value;
    const todos = selecionado === 'todos';
    const funcionarioId = todos ? null : Number(selecionado);
    const inicio = $('#historico-inicio').value;
    const fim = $('#historico-fim').value;
    if (!selecionado || (!todos && !funcionarioId)) {
        $('#historico-diarias').innerHTML = '<p class="tabela-vazia mb-0">Selecione um funcionário.</p>';
        $('#historico-total').textContent = '';
        $('#historico-contagem').textContent = '';
        $('#paginacao-historico').innerHTML = '';
        return;
    }
    if (todos && !estado.obraId) {
        notificar('Selecione uma obra.', 'warning');
        return;
    }
    if (!inicio || !fim) {
        notificar('Informe o início e o fim do período.', 'warning');
        return;
    }
    if (inicio > fim) {
        notificar('A data inicial não pode ser posterior à final.', 'warning');
        return;
    }
    const pagina = estado.paginas.historico;
    const mostrarObra = exibirObra();
    const caminho = todos
        ? `/diarias/historico?obraId=${estado.obraId}&inicio=${inicio}&fim=${fim}&pagina=${pagina}&tamanho=20`
        : `/funcionarios/${funcionarioId}/diarias/historico?inicio=${inicio}&fim=${fim}&pagina=${pagina}&tamanho=20`;
    const { itens, total, totalValor } = await apiPagina(caminho);
    const soma = totalValor ?? itens.reduce(
        (acumulado, d) => acumulado + Number(d.valor) + Number(d.adicional), 0);
    $('#historico-total').textContent = `Total do período: ${fmt(soma)}`;
    $('#historico-contagem').textContent = `${total} diária(s) no período`;
    $('#historico-diarias').innerHTML = itens.length === 0
        ? '<p class="tabela-vazia mb-0">Nenhuma diária fechada no período.</p>'
        : `<table class="table table-sm">
             <thead><tr>${todos ? '<th>Funcionário</th>' : ''}${mostrarObra ? '<th>Obra</th>' : ''}<th>Data</th><th>Período</th><th>Valor</th><th>Adicional</th><th>Total</th><th>Observação</th><th>Status</th>${podeAdministrar() ? '<th class="text-end">Ações</th>' : ''}</tr></thead>
             <tbody>${itens.map((d) => `
               <tr>
                 ${todos ? `<td>${esc(d.funcionario.nome)}</td>` : ''}
                 ${mostrarObra ? `<td>${esc(obraDoRegistro(d))}</td>` : ''}
                 <td>${dataBr(d.data)}</td>
                 <td>${d.periodoInicio && d.periodoFim ? `${dataBr(d.periodoInicio)} a ${dataBr(d.periodoFim)}` : '—'}</td>
                 <td>${fmt(d.valor)}</td>
                 <td>${fmt(d.adicional)}</td>
                 <td>${fmt(Number(d.valor) + Number(d.adicional))}</td>
                 <td>${esc(d.observacao || '—')}</td>
                 <td>${d.status}</td>
                 ${podeAdministrar() ? `<td class="text-end">
                     <button class="btn btn-sm btn-outline-danger" data-excluir-diaria="${d.id}">
                        <i class="bi bi-trash me-1"></i>Excluir</button>
                 </td>` : ''}
               </tr>`).join('')}</tbody>
           </table>`;
    renderPaginacao('#paginacao-historico', 'historico', total);
}

$('#abertas-funcionario')?.addEventListener('change', () => carregarDiariasAbertas().catch(erro));
$('#abas-diarias')?.addEventListener('click', (evento) => {
    const botao = evento.target.closest('[data-aba]');
    if (!botao) return;
    estado.abaDiarias = botao.dataset.aba;
    $$('#abas-diarias .nav-link').forEach((b) => b.classList.toggle('active', b === botao));
    ['lancar', 'abertas', 'historico'].forEach((aba) => {
        $(`#aba-diaria-${aba}`).classList.toggle('d-none', estado.abaDiarias !== aba);
    });
    if (estado.abaDiarias === 'abertas') {
        carregarDiariasAbertas().catch(erro);
    }
    if (estado.abaDiarias === 'historico') {
        estado.paginas.historico = 0;
        if ($('#historico-funcionario').value
                && $('#historico-inicio').value && $('#historico-fim').value) {
            carregarHistorico().catch(erro);
        }
    }
});
$('#btn-historico')?.addEventListener('click', () => {
    estado.paginas.historico = 0;
    carregarHistorico().catch(erro);
});
$('#historico-funcionario')?.addEventListener('change', () => {
    if (!$('#historico-funcionario').value) return;
    estado.paginas.historico = 0;
    carregarHistorico().catch(erro);
});
function caminhoPdfDiariasPeriodo() {
    const selecionado = $('#historico-funcionario').value;
    const todos = selecionado === 'todos';
    const funcionarioId = todos ? null : Number(selecionado);
    const inicio = $('#historico-inicio').value;
    const fim = $('#historico-fim').value;
    if ((!todos && !funcionarioId) || !inicio || !fim) {
        notificar('Selecione o funcionário (ou Todos) e o período.', 'warning');
        return null;
    }
    if (todos && !estado.obraId) {
        notificar('Selecione uma obra.', 'warning');
        return null;
    }
    if (inicio > fim) {
        notificar('A data inicial não pode ser posterior à final.', 'warning');
        return null;
    }
    return todos
        ? `/diarias/pdf?obraId=${estado.obraId}&inicio=${inicio}&fim=${fim}`
        : `/funcionarios/${funcionarioId}/diarias/pdf?inicio=${inicio}&fim=${fim}`;
}

$('#btn-pdf-diarias')?.addEventListener('click', () => {
    const caminho = caminhoPdfDiariasPeriodo();
    if (caminho) abrirPdf(caminho).catch(erro);
});

$('#btn-limpar-historico')?.addEventListener('click', () => {
    $('#historico-funcionario').value = '';
    $('#historico-inicio').value = '';
    $('#historico-fim').value = '';
    $('#historico-total').textContent = '';
    $('#historico-contagem').textContent = '';
    $('#historico-diarias').innerHTML = '';
    $('#paginacao-historico').innerHTML = '';
    estado.paginas.historico = 0;
});

$('#btn-pdf-diarias-abertas')?.addEventListener('click', () => {
    if (!estado.obraId) {
        notificar('Selecione uma obra.', 'warning');
        return;
    }
    const parametros = new URLSearchParams();
    parametros.set('obraId', estado.obraId);
    const funcionarioId = Number($('#abertas-funcionario').value);
    if (funcionarioId) {
        parametros.set('funcionarioId', funcionarioId);
    }
    abrirPdf(`/diarias/abertas/pdf?${parametros}`).catch(erro);
});

$('#btn-abrir-fechar-diarias')?.addEventListener('click', () => {
    const filtro = $('#abertas-funcionario').value;
    const destino = $('#fechar-funcionario');
    if (filtro && Array.from(destino.options).some((opcao) => opcao.value === filtro)) {
        destino.value = filtro;
    }
    if (!$('#fechar-inicio').value) $('#fechar-inicio').value = hoje();
    if (!$('#fechar-fim').value) $('#fechar-fim').value = hoje();
    bootstrap.Modal.getOrCreateInstance($('#modal-fechar-diarias')).show();
});

function limparFormDiaria() {
    $('#diaria-funcionario').value = '';
    $('#diaria-data').value = '';
    $('#diaria-valor').value = '';
    $('#diaria-adicional').value = '';
    $('#diaria-observacao').value = '';
    limparCamposInvalidos();
}

$('#btn-limpar-diaria')?.addEventListener('click', limparFormDiaria);

$('#form-diaria')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    try {
        const selecionado = $('#diaria-funcionario').value;
        const data = $('#diaria-data').value;
        if (!selecionado || !data) {
            notificar('Selecione o funcionário e a data.', 'warning');
            return;
        }
        if (data > hoje()) {
            notificar('A diária não pode ter data futura.', 'warning');
            return;
        }
        const valor = numeroValor('#diaria-valor');
        const adicional = numeroValor('#diaria-adicional') ?? 0;
        const observacao = $('#diaria-observacao').value || null;

        if (selecionado === 'todos') {
            if (!estado.obraId) {
                notificar('Selecione uma obra.', 'warning');
                return;
            }
            const resultado = await api('/diarias/todos', {
                method: 'POST',
                body: JSON.stringify({ obraId: estado.obraId, data, valor, adicional, observacao })
            });
            const partes = [`${resultado.diarias.length} diária(s) lançada(s)`];
            if (resultado.duplicadas) partes.push(`${resultado.duplicadas} já existia(m)`);
            if (resultado.semValor) partes.push(`${resultado.semValor} sem valor padrão`);
            notificar(`${partes.join('; ')}.`, 'success');
        } else {
            const corpo = {
                funcionarioId: Number(selecionado),
                data,
                valor,
                adicional,
                observacao
            };
            const resultado = await api('/diarias', { method: 'POST', body: JSON.stringify(corpo) });
            notificar(resultado.avisoDuplicidade
                ? 'Diária lançada, mas já existia lançamento nesse dia.'
                : 'Diária lançada com sucesso.', resultado.avisoDuplicidade ? 'warning' : 'success');
        }
        $('#diaria-valor').value = '';
        $('#diaria-observacao').value = '';
        await carregarDiariasAbertas();
    } catch (e) {
        erro(e);
    }
});

$('#form-fechar')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    try {
        const selecionado = $('#fechar-funcionario').value;
        const todos = selecionado === 'todos';
        const funcionarioId = todos ? null : Number(selecionado);
        if (!selecionado || (!todos && !funcionarioId)) {
            notificar('Selecione um funcionário ou Todos.', 'warning');
            return;
        }
        if (todos && !estado.obraId) {
            notificar('Selecione uma obra.', 'warning');
            return;
        }
        const inicio = $('#fechar-inicio').value;
        const fim = $('#fechar-fim').value;
        if (!inicio || !fim) {
            notificar('Informe o início e o fim do período.', 'warning');
            return;
        }
        if (inicio > fim) {
            notificar('A data inicial não pode ser posterior à final.', 'warning');
            return;
        }
        if (todos) {
            const pagamentos = await api('/diarias/fechar-todos', {
                method: 'POST',
                body: JSON.stringify({ obraId: estado.obraId, inicio, fim })
            });
            const total = pagamentos.reduce((soma, p) => soma + Number(p.valor), 0);
            notificar(`${pagamentos.length} pagamento(s) gerado(s), total ${fmt(total)} (pendente).`, 'success');
        } else {
            const pagamento = await api('/diarias/fechar', {
                method: 'POST',
                body: JSON.stringify({ funcionarioId, inicio, fim })
            });
            notificar(`Pagamento de ${fmt(pagamento.valor)} gerado (pendente).`, 'success');
        }
        bootstrap.Modal.getOrCreateInstance($('#modal-fechar-diarias')).hide();
        await carregarDiariasAbertas();
    } catch (e) {
        erro(e);
    }
});

function abrirEdicaoDiaria(botao) {
    const select = $('#edit-diaria-funcionario');
    const funcionarioId = botao.dataset.funcionario;
    if (!Array.from(select.options).some((opcao) => opcao.value === funcionarioId)) {
        select.add(new Option(botao.dataset.funcionarioNome || `Funcionário ${funcionarioId}`, funcionarioId));
    }
    $('#edit-diaria-id').value = botao.dataset.editarDiaria;
    select.value = funcionarioId;
    $('#edit-diaria-data').value = botao.dataset.data;
    $('#edit-diaria-data').max = hoje();
    $('#edit-diaria-valor').value = formatarValorInput(botao.dataset.valor);
    $('#edit-diaria-adicional').value = formatarValorInput(botao.dataset.adicional);
    $('#edit-diaria-observacao').value = botao.dataset.obs || '';
    bootstrap.Modal.getOrCreateInstance($('#modal-diaria')).show();
}

$('#diarias-abertas')?.addEventListener('click', async (evento) => {
    const excluir = evento.target.closest('[data-excluir-diaria]');
    if (excluir) {
        if (!confirm('Excluir esta diária? Esta ação não pode ser desfeita.')) return;
        try {
            await api(`/diarias/${excluir.dataset.excluirDiaria}`, { method: 'DELETE' });
            notificar('Diária excluída.');
            await carregarDiariasAbertas();
        } catch (e) {
            erro(e);
        }
        return;
    }
    const botao = evento.target.closest('[data-editar-diaria]');
    if (!botao) return;
    abrirEdicaoDiaria(botao);
});

$('#historico-diarias')?.addEventListener('click', async (evento) => {
    const excluir = evento.target.closest('[data-excluir-diaria]');
    if (!excluir) return;
    if (!confirm('Excluir esta diária? Se o pagamento já foi efetuado, o gasto correspondente será ajustado. Esta ação não pode ser desfeita.')) return;
    try {
        await api(`/diarias/${excluir.dataset.excluirDiaria}`, { method: 'DELETE' });
        notificar('Diária excluída.');
        await carregarHistorico();
    } catch (e) {
        erro(e);
    }
});

$('#form-editar-diaria')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    const id = $('#edit-diaria-id').value;
    const corpo = {
        funcionarioId: Number($('#edit-diaria-funcionario').value),
        data: $('#edit-diaria-data').value,
        valor: numeroValor('#edit-diaria-valor'),
        adicional: numeroValor('#edit-diaria-adicional') ?? 0,
        observacao: $('#edit-diaria-observacao').value.trim()
    };
    if (!corpo.funcionarioId || !corpo.data) {
        notificar('Selecione o funcionário e a data.', 'warning');
        return;
    }
    if (corpo.data > hoje()) {
        notificar('A diária não pode ter data futura.', 'warning');
        return;
    }
    if (corpo.valor === null || corpo.valor <= 0) {
        notificar('Informe um valor de diária maior que zero.', 'warning');
        return;
    }
    if (corpo.adicional < 0) {
        notificar('O adicional não pode ser negativo.', 'warning');
        return;
    }
    try {
        const filtroAtual = Number($('#abertas-funcionario').value);
        await api(`/diarias/${id}`, { method: 'PATCH', body: JSON.stringify(corpo) });
        bootstrap.Modal.getOrCreateInstance($('#modal-diaria')).hide();
        if (corpo.funcionarioId !== filtroAtual) {
            $('#abertas-funcionario').value = String(corpo.funcionarioId);
        }
        notificar('Diária atualizada. A alteração foi auditada.');
        await carregarDiariasAbertas();
    } catch (e) {
        erro(e);
    }
});

/* ---------------------------------------------------------- pagamentos --- */

$('#form-filtro-pagamentos')?.addEventListener('submit', (evento) => {
    evento.preventDefault();
    estado.paginas.pagamentos = 0;
    carregarPagamentos().catch(erro);
});

$('#btn-limpar-filtro-pagamentos')?.addEventListener('click', () => {
    $('#filtro-tipo').value = '';
    $('#filtro-status').value = '';
    $('#filtro-inicio').value = '';
    $('#filtro-fim').value = '';
    estado.paginas.pagamentos = 0;
    carregarPagamentos().catch(erro);
});

function parametrosPagamentos() {
    const parametros = new URLSearchParams();
    if (estado.obraId) parametros.set('obraId', estado.obraId);
    if ($('#filtro-tipo').value) parametros.set('tipo', $('#filtro-tipo').value);
    if ($('#filtro-status').value) parametros.set('status', $('#filtro-status').value);
    if ($('#filtro-inicio').value) parametros.set('inicio', $('#filtro-inicio').value);
    if ($('#filtro-fim').value) parametros.set('fim', $('#filtro-fim').value);
    return parametros;
}

$('#btn-pdf-pagamentos')?.addEventListener('click', () => {
    abrirPdf(`/pagamentos/pdf?${parametrosPagamentos()}`).catch(erro);
});

async function carregarPagamentos() {
    const parametros = parametrosPagamentos();
    parametros.set('pagina', estado.paginas.pagamentos);
    parametros.set('tamanho', 20);

    const { itens, total } = await apiPagina(`/pagamentos?${parametros}`);
    const podePagar = podeAdministrar() || estado.usuario.perfil === 'FINANCEIRO'
        || (estado.usuario.perfil === 'USUARIO' && temPermissao('PAGAMENTOS'));
    const mostrarObra = exibirObra();
    const elegivel = (p) => (typeof p.podePagar === 'boolean' ? p.podePagar : podePagar);

    $('#lista-pagamentos').innerHTML = itens.length === 0
        ? '<p class="tabela-vazia mb-0">Nenhum pagamento encontrado.</p>'
        : `<table class="table table-sm align-middle">
             <thead><tr>${mostrarObra ? '<th>Obra</th>' : ''}<th>Favorecido</th><th>Tipo</th><th>Valor</th><th>Data Pagamento</th><th>Período</th><th>PIX</th><th>Status</th><th class="text-end">Ações</th></tr></thead>
             <tbody>${itens.map((p) => `
               <tr>
                 ${mostrarObra ? `<td>${esc(obraDoRegistro(p))}</td>` : ''}
                 <td>${esc(p.favorecido)}</td>
                 <td>${p.tipo === 'DIARIA' ? 'Diária' : 'Ordem de compra'}</td>
                 <td>${fmt(p.valor)}</td>
                 <td>${dataIsoBr(p.pagoEm || p.criadoEm)}</td>
                 <td>${p.periodoInicio ? dataBr(p.periodoInicio) + ' a ' + dataBr(p.periodoFim) : '—'}</td>
                 <td>${p.chavePix ? esc(p.chavePix) : '<span class="text-muted">oculto</span>'}</td>
                 <td><span class="badge text-bg-${p.status === 'PAGO' ? 'success' : 'warning'}">${p.status}</span></td>
                 <td class="text-end">
                   ${p.status === 'PENDENTE' && elegivel(p)
                    ? `<button class="btn btn-sm btn-success" data-pagar="${p.id}"
                              data-favorecido="${esc(p.favorecido)}">
                         <i class="bi bi-calendar-check me-1"></i>Pagar</button>` : ''}
                   ${p.status === 'PENDENTE' && p.tipo === 'ORDEM_COMPRA' && !elegivel(p)
                    ? '<span class="text-muted small me-2">Aguardando aprovação</span>' : ''}
                   ${podePagar
                    ? `<button class="btn btn-sm btn-outline-danger" data-excluir-pagamento="${p.id}"
                              data-status="${p.status}" title="Excluir pagamento">
                         <i class="bi bi-trash me-1"></i>Excluir pagamento</button>` : ''}
                 </td>
               </tr>`).join('')}</tbody>
           </table>`;
    renderPaginacao('#paginacao-pagamentos', 'pagamentos', total);
}

function abrirModalPagamento(id, favorecido) {
    if (!$('#modal-pagar-pagamento')) return false;
    $('#pagar-pagamento-id').value = id;
    $('#pagar-pagamento-favorecido').textContent = favorecido || '';
    const data = $('#pagar-data');
    data.max = hoje();
    data.value = hoje();
    bootstrap.Modal.getOrCreateInstance($('#modal-pagar-pagamento')).show();
    return true;
}

$('#form-pagar-pagamento')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    const id = $('#pagar-pagamento-id').value;
    const data = $('#pagar-data').value;
    if (!data) {
        notificar('Selecione a data do pagamento.', 'warning');
        return;
    }
    if (data > hoje()) {
        notificar('A data do pagamento não pode ser futura.', 'warning');
        return;
    }
    const botao = $('#btn-confirmar-pagamento');
    botao.disabled = true;
    try {
        await api(`/pagamentos/${id}/pagar?data=${encodeURIComponent(data)}`, { method: 'POST' });
        bootstrap.Modal.getOrCreateInstance($('#modal-pagar-pagamento')).hide();
        notificar('Pagamento realizado e gasto registrado.');
        await carregarPagamentos();
    } catch (e) {
        erro(e);
    } finally {
        botao.disabled = false;
    }
});

$('#lista-pagamentos')?.addEventListener('click', async (evento) => {
    const pagar = evento.target.closest('[data-pagar]');
    const excluirPagamento = evento.target.closest('[data-excluir-pagamento]');
    try {
        if (pagar) {
            if (abrirModalPagamento(pagar.dataset.pagar, pagar.dataset.favorecido)) return;
            if (!confirm('Confirmar pagamento? Um gasto será gerado.')) return;
            await api(`/pagamentos/${pagar.dataset.pagar}/pagar`, { method: 'POST' });
            notificar('Pagamento realizado e gasto registrado.');
            await carregarPagamentos();
        }
        if (excluirPagamento) {
            const pago = excluirPagamento.dataset.status === 'PAGO';
            if (!confirm(pago
                ? 'Excluir este pagamento já realizado? O gasto gerado será removido e os status serão revertidos.'
                : 'Excluir este pagamento pendente? Esta ação não pode ser desfeita.')) return;
            await api(`/pagamentos/${excluirPagamento.dataset.excluirPagamento}`, { method: 'DELETE' });
            notificar('Pagamento excluído.');
            await carregarPagamentos();
        }
    } catch (e) {
        erro(e);
    }
});

/* -------------------------------------------------------------- gastos --- */

$('#form-filtro-gastos')?.addEventListener('submit', (evento) => {
    evento.preventDefault();
    estado.paginas.gastos = 0;
    carregarGastos().catch(erro);
});

function parametrosGastos() {
    const parametros = new URLSearchParams();
    if (estado.obraId) parametros.set('obraId', estado.obraId);
    if ($('#gasto-categoria').value) parametros.set('categoria', $('#gasto-categoria').value);
    if ($('#gasto-inicio').value) parametros.set('inicio', $('#gasto-inicio').value);
    if ($('#gasto-fim').value) parametros.set('fim', $('#gasto-fim').value);
    return parametros;
}

$('#btn-pdf-gastos')?.addEventListener('click', () => {
    abrirPdf(`/gastos/pdf?${parametrosGastos()}`).catch(erro);
});

async function carregarGastos() {
    const parametros = parametrosGastos();
    parametros.set('pagina', estado.paginas.gastos);
    parametros.set('tamanho', 20);
    const { itens, total, corpo } = await apiPagina(`/gastos?${parametros}`);
    const mostrarObra = exibirObra();
    $('#gastos-total').textContent = fmt(corpo ? corpo.total : 0);
    $('#lista-gastos').innerHTML = itens.length === 0
        ? '<p class="tabela-vazia mb-0">Nenhum gasto no período.</p>'
        : `<table class="table table-sm">
             <thead><tr>${mostrarObra ? '<th>Obra</th>' : ''}<th>Data</th><th>Fornecedor</th><th>Categoria</th><th>Descrição</th><th>Origem</th><th>Valor</th></tr></thead>
             <tbody>${itens.map((g) => `
               <tr>
                 ${mostrarObra ? `<td>${esc(obraDoRegistro(g))}</td>` : ''}
                 <td>${dataBr(g.data)}</td>
                 <td>${esc(g.fornecedorNome || '—')}</td>
                 <td>${esc(ROTULOS_CATEGORIA_GASTO[g.categoria] || g.categoria)}</td>
                 <td>${esc(g.descricao)}</td>
                 <td>${esc(ROTULOS_ORIGEM_GASTO[g.origemTipo] || g.origemTipo)}</td>
                 <td>${fmt(g.valor)}</td>
               </tr>`).join('')}</tbody>
           </table>`;
    renderPaginacao('#paginacao-gastos', 'gastos', total);
}

/* -------------------------------------------------------------- compras -- */

$('#abas-compras')?.addEventListener('click', (evento) => {
    const botao = evento.target.closest('[data-aba]');
    if (!botao) return;
    estado.abaCompras = botao.dataset.aba;
    $$('#abas-compras .nav-link').forEach((b) => b.classList.toggle('active', b === botao));
    $('#aba-pedidos').classList.toggle('d-none', estado.abaCompras !== 'pedidos');
    $('#aba-ordens').classList.toggle('d-none', estado.abaCompras !== 'ordens');
});

function atualizarCamposDestinatario() {
    const avulso = $('#pedido-destinatario').value === 'AVULSO';
    $('#campo-fornecedor').classList.toggle('d-none', avulso);
    $('#campo-avulso-nome').classList.toggle('d-none', !avulso);
    $('#campo-avulso-contato').classList.toggle('d-none', !avulso);
    $('#campos-fornecedor').classList.toggle('d-none', avulso);
    atualizarDadosFornecedor();
}

function atualizarDadosFornecedor() {
    const select = $('#pedido-fornecedor');
    if (!select) return;
    const id = Number(select.value);
    const fornecedor = estado.fornecedores.find((item) => Number(item.id) === id);
    $('#pedido-fornecedor-documento').value = fornecedor
        ? documentoComMascara(fornecedor.tipoDocumento, fornecedor.documento) : '';
    $('#pedido-fornecedor-contato').value = fornecedor ? (fornecedor.contato || '') : '';
    $('#pedido-fornecedor-telefone').value = fornecedor && fornecedor.telefone
        ? mascaraTelefone(fornecedor.telefone) : '';
}

$('#pedido-destinatario')?.addEventListener('change', atualizarCamposDestinatario);
$('#pedido-fornecedor')?.addEventListener('change', atualizarDadosFornecedor);

function adicionarLinhaItem(item = {}) {
    const linha = document.createElement('div');
    linha.className = 'row g-1 mb-1 item-pedido';
    linha.innerHTML = `
        <div class="col-5"><input class="form-control form-control-sm item-descricao" placeholder="Descrição" required></div>
        <div class="col-2"><input type="number" step="0.01" min="0.01" class="form-control form-control-sm item-quantidade" placeholder="Qtd" required></div>
        <div class="col-2"><input class="form-control form-control-sm item-unidade" placeholder="UN" value="UN"></div>
        <div class="col-2"><input class="form-control form-control-sm item-observacao" placeholder="Obs."></div>
        <div class="col-1"><button type="button" class="btn btn-sm btn-outline-danger w-100 btn-remover-item"
            title="Remover item" aria-label="Remover item"><i class="bi bi-trash"></i></button></div>`;
    linha.querySelector('.item-descricao').value = item.descricao || '';
    linha.querySelector('.item-quantidade').value = item.quantidade ?? '';
    linha.querySelector('.item-unidade').value = item.unidade || 'UN';
    linha.querySelector('.item-observacao').value = item.observacao || '';
    $('#itens-pedido').appendChild(linha);
}

$('#btn-add-item')?.addEventListener('click', adicionarLinhaItem);
$('#itens-pedido')?.addEventListener('click', (evento) => {
    if (evento.target.closest('.btn-remover-item')) {
        evento.target.closest('.item-pedido').remove();
    }
});

async function carregarCompras() {
    adicionarLinhaItemSeVazio();
    if (!estado.obraId) {
        const aviso = '<p class="tabela-vazia mb-0">Selecione ou cadastre uma obra.</p>';
        $('#lista-pedidos').innerHTML = aviso;
        $('#lista-ordens').innerHTML = aviso;
        $('#paginacao-pedidos').innerHTML = '';
        $('#paginacao-ordens').innerHTML = '';
        return;
    }
    const [pedidos, ordens] = await Promise.all([
        apiPagina(`/pedidos?obraId=${estado.obraId}&pagina=${estado.paginas.pedidos}&tamanho=20`),
        apiPagina(`/ordens?obraId=${estado.obraId}&pagina=${estado.paginas.ordens}&tamanho=20`)
    ]);
    renderPedidos(pedidos.itens);
    renderOrdens(ordens.itens);
    renderPaginacao('#paginacao-pedidos', 'pedidos', pedidos.total);
    renderPaginacao('#paginacao-ordens', 'ordens', ordens.total);
}

function adicionarLinhaItemSeVazio() {
    if ($('#itens-pedido').children.length === 0) {
        adicionarLinhaItem();
    }
}

$('#form-pedido')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    try {
        if (!estado.obraId) {
            notificar('Selecione ou cadastre uma obra antes de criar o pedido.', 'warning');
            return;
        }
        const avulso = $('#pedido-destinatario').value === 'AVULSO';
        if (!avulso && !Number($('#pedido-fornecedor').value)) {
            notificar('Selecione um fornecedor.', 'warning');
            return;
        }
        const itens = $$('.item-pedido').map((linha) => ({
            descricao: linha.querySelector('.item-descricao').value.trim(),
            quantidade: Number(linha.querySelector('.item-quantidade').value),
            unidade: linha.querySelector('.item-unidade').value.trim() || 'UN',
            observacao: linha.querySelector('.item-observacao').value.trim() || null
        })).filter((item) => item.descricao);

        if (itens.length === 0) {
            notificar('Informe ao menos um item.', 'warning');
            return;
        }

        const editando = estado.editando.pedido;
        const pedido = await api(editando ? `/pedidos/${editando}` : '/pedidos', {
            method: editando ? 'PUT' : 'POST',
            body: JSON.stringify({
                obraId: estado.obraId,
                destinatarioTipo: $('#pedido-destinatario').value,
                fornecedorId: avulso ? null : Number($('#pedido-fornecedor').value),
                destinatarioNome: avulso ? $('#pedido-nome').value.trim() : null,
                contato: avulso ? $('#pedido-contato').value.trim() : null,
                solicitanteNome: $('#pedido-solicitante-nome').value.trim() || null,
                solicitanteTelefone: $('#pedido-solicitante-telefone').value.trim() || null,
                itens
            })
        });
        notificar(editando ? `Pedido ${pedido.numero} atualizado.` : `Pedido ${pedido.numero} criado.`);
        limparFormPedido();
        await carregarCompras();
    } catch (e) {
        erro(e);
    }
});

function editarPedido(pedido) {
    estado.editando.pedido = pedido.id;
    $('#pedido-destinatario').value = pedido.destinatarioTipo;
    atualizarCamposDestinatario();

    const fornecedor = $('#pedido-fornecedor');
    if (pedido.fornecedor) {
        const existe = Array.from(fornecedor.options)
            .some((opcao) => Number(opcao.value) === Number(pedido.fornecedor.id));
        if (!existe) {
            fornecedor.insertAdjacentHTML('beforeend',
                `<option value="${pedido.fornecedor.id}">${esc(pedido.fornecedor.nome)} (inativo)</option>`);
        }
        fornecedor.value = String(pedido.fornecedor.id);
    } else {
        fornecedor.value = '';
    }
    atualizarDadosFornecedor();
    if (pedido.fornecedor) {
        $('#pedido-fornecedor-documento').value =
            documentoComMascara(pedido.fornecedor.tipoDocumento, pedido.fornecedor.documento);
        $('#pedido-fornecedor-contato').value = pedido.fornecedor.contato || '';
        $('#pedido-fornecedor-telefone').value = pedido.fornecedor.telefone
            ? mascaraTelefone(pedido.fornecedor.telefone) : '';
    }
    $('#pedido-nome').value = pedido.destinatarioNome || '';
    $('#pedido-contato').value = pedido.contato || '';
    $('#pedido-solicitante-nome').value = pedido.solicitanteNome || '';
    $('#pedido-solicitante-telefone').value = pedido.solicitanteTelefone
        ? mascaraTelefone(pedido.solicitanteTelefone) : '';

    $('#itens-pedido').innerHTML = '';
    const itens = Array.isArray(pedido.itens) ? pedido.itens : [];
    if (itens.length === 0) {
        adicionarLinhaItem();
    } else {
        itens.forEach((item) => adicionarLinhaItem(item));
    }

    $('#titulo-form-pedido').innerHTML = '<i class="bi bi-pencil-square me-1"></i>Editar pedido';
    $('#btn-pedido').innerHTML = '<i class="bi bi-check2 me-1"></i>Salvar alterações';
    $('#btn-cancelar-edicao-pedido').classList.remove('d-none');
    $('#form-pedido').scrollIntoView({ behavior: 'smooth', block: 'center' });
}

function limparFormPedido() {
    estado.editando.pedido = null;
    $('#pedido-destinatario').value = 'FORNECEDOR';
    $('#pedido-nome').value = '';
    $('#pedido-contato').value = '';
    $('#pedido-solicitante-nome').value = estado.usuario ? estado.usuario.nome : '';
    $('#pedido-solicitante-telefone').value = '';
    $('#itens-pedido').innerHTML = '';
    adicionarLinhaItem();
    atualizarCamposDestinatario();
    $('#titulo-form-pedido').textContent = 'Novo pedido';
    $('#btn-pedido').textContent = 'Criar Pedido';
    $('#btn-cancelar-edicao-pedido').classList.add('d-none');
}

$('#btn-cancelar-edicao-pedido')?.addEventListener('click', limparFormPedido);

function renderPedidos(pedidos) {
    const mostrarObra = exibirObra();
    $('#lista-pedidos').innerHTML = pedidos.length === 0
        ? '<p class="tabela-vazia mb-0">Nenhum pedido cadastrado.</p>'
        : `<table class="table table-sm align-middle">
             <thead><tr><th>Número</th>${mostrarObra ? '<th>Obra</th>' : ''}<th>Destinatário</th><th>Itens</th><th>Status</th><th class="text-end">Ações</th></tr></thead>
             <tbody>${pedidos.map((p) => `
               <tr>
                 <td><strong>${esc(p.numero)}</strong></td>
                 ${mostrarObra ? `<td>${esc(obraDoRegistro(p))}</td>` : ''}
                 <td>${esc(p.destinatarioNome || (p.fornecedor && p.fornecedor.nome) || '—')}</td>
                 <td>${p.itens.length}</td>
                 <td><span class="badge text-bg-${
                        pedidoFaturado(p.status) ? 'success'
                            : pedidoCancelado(p.status) ? 'danger' : 'secondary'
                    }">${rotuloStatusPedido(p.status)}</span></td>
                 <td class="text-end text-nowrap">
                   <button class="btn btn-sm btn-outline-dark" data-pdf-pedido="${p.id}">
                     <i class="bi bi-file-earmark-pdf me-1"></i>PDF</button>
                   ${!pedidoCancelado(p.status) && !pedidoFaturado(p.status)
                    ? `<button class="btn btn-sm btn-outline-secondary" data-editar-pedido="${p.id}">
                       <i class="bi bi-pencil-square me-1"></i>Editar</button>` : ''}
                   ${!pedidoFaturado(p.status)
                    ? `<button class="btn btn-sm btn-outline-danger" data-excluir-pedido="${p.id}"
                             data-status="${p.status}">
                       <i class="bi bi-trash me-1"></i>Excluir</button>` : ''}
                   ${pedidoEnviado(p.status) && p.fornecedor
                    ? `<button class="btn btn-sm btn-outline-primary" data-gerar-ordem="${p.id}">
                       <i class="bi bi-arrow-right-circle me-1"></i>Gerar ordem</button>` : ''}
                   ${pedidoEnviado(p.status)
                    ? `<button class="btn btn-sm btn-outline-danger" data-cancelar-pedido="${p.id}">
                       <i class="bi bi-x-octagon me-1"></i>Cancelar pedido</button>` : ''}
                   ${pedidoCancelado(p.status)
                    ? `<button class="btn btn-sm btn-outline-success" data-reativar-pedido="${p.id}">
                       <i class="bi bi-arrow-counterclockwise me-1"></i>Reativar pedido</button>` : ''}
                 </td>
               </tr>`).join('')}</tbody>
           </table>`;
}

function renderOrdens(ordens) {
    const mostrarObra = exibirObra();
    $('#lista-ordens').innerHTML = ordens.length === 0
        ? '<p class="tabela-vazia mb-0">Nenhuma ordem cadastrada.</p>'
        : `<table class="table table-sm align-middle">
             <thead><tr><th>Número</th>${mostrarObra ? '<th>Obra</th>' : ''}<th>Fornecedor</th><th>Assunto</th><th>Valor</th><th>Status</th><th>Anexo</th><th class="text-end">Ações</th></tr></thead>
             <tbody>${ordens.map((o) => `
               <tr>
                 <td><strong>${esc(o.numero)}</strong></td>
                 ${mostrarObra ? `<td>${esc(obraDoRegistro(o))}</td>` : ''}
                 <td>${esc(o.fornecedor.nome)}</td>
                 <td>${esc(o.assunto || '—')}</td>
                 <td>${fmt(o.valorTotal)}</td>
                 <td><span class="badge text-bg-${
                        o.status === 'PAGA' ? 'success' : o.status === 'CANCELADA' ? 'danger' : 'secondary'
                    }">${rotuloStatusOrdem(o.status)}</span></td>
                 <td>${o.anexoCaminho
                        ? `<a href="/api/ordens/${o.id}/anexo" target="_blank" rel="noopener">
                             <img class="miniatura" src="/api/ordens/${o.id}/anexo/preview"
                                  alt="Anexo da ordem ${esc(o.numero)}"></a>`
                        : '—'}</td>
                 <td class="text-end text-nowrap">
                   ${o.status === 'CRIADA'
                        ? `<button class="btn btn-sm btn-outline-secondary" data-editar-ordem="${o.id}">
                           <i class="bi bi-pencil-square me-1"></i>Editar</button>
                           <button class="btn btn-sm btn-outline-success" data-aprovar="${o.id}">
                           <i class="bi bi-check2-circle me-1"></i>Aprovar</button>` : ''}
                   ${['CRIADA', 'APROVADA', 'PAGA'].includes(o.status)
                        ? `<button class="btn btn-sm btn-outline-danger" data-cancelar-ordem="${o.id}"
                                 data-status="${o.status}">
                         <i class="bi bi-x-octagon me-1"></i>${o.status === 'PAGA' ? 'Cancelar pagamento' : 'Cancelar'}</button>` : ''}
                   ${o.status !== 'PAGA'
                        ? `<button class="btn btn-sm btn-outline-secondary" data-anexar="${o.id}">
                           <i class="bi bi-paperclip me-1"></i>Anexo</button>
                           <button class="btn btn-sm btn-outline-secondary" data-camera-ordem="${o.id}">
                           <i class="bi bi-camera me-1"></i>Foto</button>` : ''}
                   ${o.status !== 'PAGA' && o.anexoCaminho
                        ? `<button class="btn btn-sm btn-outline-danger" data-remover-anexo-ordem="${o.id}">
                           <i class="bi bi-x-circle me-1"></i>Remover anexo</button>` : ''}
                   <button class="btn btn-sm btn-outline-dark" data-pdf-ordem="${o.id}">
                     <i class="bi bi-file-earmark-pdf me-1"></i>PDF</button>
                   ${ordemCancelada(o.status)
                        ? `<button class="btn btn-sm btn-outline-success" data-reativar-ordem="${o.id}">
                         <i class="bi bi-arrow-counterclockwise me-1"></i>Reativar</button>` : ''}
                   ${o.status !== 'PAGA'
                        ? `<button class="btn btn-sm btn-outline-danger" data-excluir-ordem="${o.id}">
                         <i class="bi bi-trash me-1"></i>Excluir</button>` : ''}
                 </td>
               </tr>`).join('')}</tbody>
           </table>`;
}

let arquivoOrdemCamera = null;

$('#ordem-camera')?.addEventListener('click', () => {
    escolherArquivo(true, (arquivo) => {
        arquivoOrdemCamera = arquivo;
        try {
            const transferencia = new DataTransfer();
            transferencia.items.add(arquivo);
            $('#ordem-anexo').files = transferencia.files;
        } catch (e) {
            // Alguns navegadores não permitem alterar input.files; o arquivo fica na variável.
        }
        notificar('Foto capturada. Ela será enviada ao criar a ordem.');
    });
});

$('#ordem-anexo')?.addEventListener('change', () => {
    arquivoOrdemCamera = null;
});

$('#form-ordem')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    try {
        if (!estado.obraId) {
            notificar('Selecione ou cadastre uma obra antes de criar a solicitação.', 'warning');
            return;
        }
        if (!Number($('#ordem-fornecedor').value)) {
            notificar('Selecione um fornecedor.', 'warning');
            return;
        }
        const valor = numeroValor('#ordem-valor');
        if (valor === null || valor <= 0) {
            notificar('Informe um valor válido.', 'warning');
            return;
        }
        const editando = estado.editando.ordem;
        const arquivo = $('#ordem-anexo').files[0] || arquivoOrdemCamera;
        const assunto = $('#ordem-assunto').value.trim() || null;
        const ordem = editando
            ? await api(`/ordens/${editando}`, {
                method: 'PUT',
                body: JSON.stringify({
                    fornecedorId: Number($('#ordem-fornecedor').value),
                    valorTotal: valor,
                    assunto
                })
            })
            : await api('/ordens', {
                method: 'POST',
                body: JSON.stringify({
                    obraId: estado.obraId,
                    fornecedorId: Number($('#ordem-fornecedor').value),
                    valorTotal: valor,
                    assunto
                })
            });
        let falhaAnexo = null;
        if (arquivo) {
            try {
                await enviarArquivo(`/ordens/${ordem.id}/anexo`, arquivo);
            } catch (e) {
                falhaAnexo = e;
            }
        }
        limparFormOrdem();
        await carregarCompras();
        if (falhaAnexo) {
            notificar(`Solicitação ${ordem.numero} salva, mas o anexo não foi enviado: ${falhaAnexo.message}`, 'warning');
        } else {
            notificar(`Solicitação ${ordem.numero} ${editando ? 'atualizada' : 'criada'}${arquivo ? ' com anexo' : ''}.`);
        }
    } catch (e) {
        erro(e);
    }
});

function editarOrdem(ordem) {
    estado.editando.ordem = ordem.id;
    const fornecedor = $('#ordem-fornecedor');
    const existe = Array.from(fornecedor.options)
        .some((opcao) => Number(opcao.value) === Number(ordem.fornecedor.id));
    if (!existe) {
        fornecedor.insertAdjacentHTML('beforeend',
            `<option value="${ordem.fornecedor.id}">${esc(ordem.fornecedor.nome)} (inativo)</option>`);
    }
    fornecedor.value = String(ordem.fornecedor.id);
    $('#ordem-valor').value = formatarValorInput(ordem.valorTotal);
    $('#ordem-assunto').value = ordem.assunto || '';
    $('#ordem-anexo').value = '';
    arquivoOrdemCamera = null;
    $('#titulo-form-ordem').innerHTML = '<i class="bi bi-pencil-square me-1"></i>Editar solicitação de pagamento';
    $('#btn-ordem').innerHTML = '<i class="bi bi-check2 me-1"></i>Salvar alterações';
    $('#btn-cancelar-edicao-ordem').classList.remove('d-none');
    $('#form-ordem').scrollIntoView({ behavior: 'smooth', block: 'center' });
}

function limparFormOrdem() {
    estado.editando.ordem = null;
    $('#ordem-valor').value = '';
    $('#ordem-assunto').value = '';
    $('#ordem-anexo').value = '';
    arquivoOrdemCamera = null;
    $('#titulo-form-ordem').innerHTML = '<i class="bi bi-plus-circle me-1"></i>Nova solicitação de pagamento';
    $('#btn-ordem').textContent = 'Criar solicitação';
    $('#btn-cancelar-edicao-ordem').classList.add('d-none');
}

$('#btn-cancelar-edicao-ordem')?.addEventListener('click', limparFormOrdem);

$('#lista-pedidos')?.addEventListener('click', async (evento) => {
    const gerar = evento.target.closest('[data-gerar-ordem]');
    const cancelar = evento.target.closest('[data-cancelar-pedido]');
    const reativar = evento.target.closest('[data-reativar-pedido]');
    const editar = evento.target.closest('[data-editar-pedido]');
    const excluir = evento.target.closest('[data-excluir-pedido]');
    const pdf = evento.target.closest('[data-pdf-pedido]');
    try {
        if (editar) {
            const pedido = await api(`/pedidos/${editar.dataset.editarPedido}`);
            editarPedido(pedido);
        }
        if (excluir) {
            const id = Number(excluir.dataset.excluirPedido);
            if (pedidoVirouOrdem(excluir.dataset.status)) {
                if (!confirm('Este pedido já gerou solicitação de pagamento. '
                        + 'Excluir o pedido também cancela a solicitação pendente. Continuar?')) return;
            } else if (!confirm('Excluir este pedido? Esta ação não pode ser desfeita.')) {
                return;
            }
            await api(`/pedidos/${id}`, { method: 'DELETE' });
            notificar('Pedido excluído.');
            if (estado.editando.pedido === id) limparFormPedido();
            await carregarCompras();
        }
        if (gerar) {
            const valor = prompt('Valor total da ordem de compra:');
            if (valor === null) return;
            const ordem = await api('/ordens', {
                method: 'POST',
                body: JSON.stringify({
                    obraId: estado.obraId,
                    pedidoId: Number(gerar.dataset.gerarOrdem),
                    valorTotal: numeroValor(valor)
                })
            });
            notificar(`Ordem ${ordem.numero} criada a partir do pedido.`);
            await carregarCompras();
        }
        if (cancelar) {
            if (!confirm('Cancelar este pedido?')) return;
            await api(`/pedidos/${cancelar.dataset.cancelarPedido}/cancelar`, { method: 'POST' });
            notificar('Pedido cancelado.');
            await carregarCompras();
        }
        if (reativar) {
            if (!confirm('Reativar este pedido cancelado? Ele voltará a ficar disponível.')) return;
            await api(`/pedidos/${reativar.dataset.reativarPedido}/reativar`, { method: 'POST' });
            notificar('Pedido reativado.');
            await carregarCompras();
        }
        if (pdf) {
            await abrirPdf(`/pedidos/${pdf.dataset.pdfPedido}/pdf`);
        }
    } catch (e) {
        erro(e);
    }
});

$('#lista-ordens')?.addEventListener('click', async (evento) => {
    const aprovar = evento.target.closest('[data-aprovar]');
    const cancelar = evento.target.closest('[data-cancelar-ordem]');
    const anexar = evento.target.closest('[data-anexar]');
    const camera = evento.target.closest('[data-camera-ordem]');
    const editar = evento.target.closest('[data-editar-ordem]');
    const removerAnexo = evento.target.closest('[data-remover-anexo-ordem]');
    const reativar = evento.target.closest('[data-reativar-ordem]');
    const excluir = evento.target.closest('[data-excluir-ordem]');
    const pdf = evento.target.closest('[data-pdf-ordem]');
    try {
        if (aprovar) {
            await api(`/ordens/${aprovar.dataset.aprovar}/aprovar`, { method: 'POST' });
            notificar('Ordem aprovada e pagamento pendente criado.');
            await carregarCompras();
        }
        if (cancelar) {
            const pago = cancelar.dataset.status === 'PAGA';
            const mensagem = pago
                ? 'Cancelar o pagamento desta solicitação? O gasto será estornado, '
                    + 'a solicitação voltará para APROVADA com o pagamento pendente '
                    + 'e o pedido de origem deixará de estar faturado.'
                : 'Cancelar esta ordem? O pagamento pendente será removido.';
            if (!confirm(mensagem)) return;
            await api(`/ordens/${cancelar.dataset.cancelarOrdem}/cancelar`, { method: 'POST' });
            notificar(pago
                ? 'Pagamento estornado. A solicitação voltou para APROVADA e o pagamento está pendente.'
                : 'Ordem cancelada.');
            await carregarCompras();
        }
        if (anexar) {
            escolherArquivo(false, async (arquivo) => {
                try {
                    await enviarArquivo(`/ordens/${anexar.dataset.anexar}/anexo`, arquivo);
                    notificar('Anexo enviado.');
                    await carregarCompras();
                } catch (e) {
                    erro(e);
                }
            });
        }
        if (camera) {
            escolherArquivo(true, async (arquivo) => {
                try {
                    await enviarArquivo(`/ordens/${camera.dataset.cameraOrdem}/anexo`, arquivo);
                    notificar('Foto enviada.');
                    await carregarCompras();
                } catch (e) {
                    erro(e);
                }
            });
        }
        if (editar) {
            const ordem = await api(`/ordens/${editar.dataset.editarOrdem}`);
            editarOrdem(ordem);
        }
        if (removerAnexo) {
            if (!confirm('Remover o anexo desta solicitação de pagamento?')) return;
            await api(`/ordens/${removerAnexo.dataset.removerAnexoOrdem}/anexo`, { method: 'DELETE' });
            notificar('Anexo removido.');
            await carregarCompras();
        }
        if (reativar) {
            if (!confirm('Reativar esta solicitação cancelada? Ela voltará para o status Criada.')) return;
            await api(`/ordens/${reativar.dataset.reativarOrdem}/reativar`, { method: 'POST' });
            notificar('Solicitação reativada.');
            await carregarCompras();
        }
        if (excluir) {
            if (!confirm('Excluir esta solicitação de pagamento? Esta ação não pode ser desfeita.')) return;
            await api(`/ordens/${excluir.dataset.excluirOrdem}`, { method: 'DELETE' });
            notificar('Solicitação de pagamento excluída.');
            if (estado.editando.ordem === Number(excluir.dataset.excluirOrdem)) {
                limparFormOrdem();
            }
            await carregarCompras();
        }
        if (pdf) {
            await abrirPdf(`/ordens/${pdf.dataset.pdfOrdem}/pdf`);
        }
    } catch (e) {
        erro(e);
    }
});

/* ---------------------------------------------------------- prestações --- */

$('#form-prestacao')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    try {
        if (!estado.obraId) {
            notificar('Selecione ou cadastre uma obra antes de abrir a prestação.', 'warning');
            return;
        }
        if (!$('#prestacao-data').value || $('#prestacao-data').value > hoje()) {
            notificar('A data de abertura não pode ser futura.', 'warning');
            return;
        }
        const valor = numeroValor('#prestacao-valor') ?? 0;
        if (valor < 0) {
            notificar('Informe um valor recebido válido.', 'warning');
            return;
        }
        const prestacao = await api('/prestacoes', {
            method: 'POST',
            body: JSON.stringify({
                obraId: estado.obraId,
                titulo: $('#prestacao-titulo').value.trim(),
                dataAbertura: $('#prestacao-data').value,
                valorRecebido: valor
            })
        });
        notificar('Prestação aberta.');
        $('#prestacao-titulo').value = '';
        $('#prestacao-valor').value = '';
        estado.prestacaoId = prestacao.id;
        mostrarAbaPrestacao('lancamentos');
        await carregarPrestacoes();
    } catch (e) {
        erro(e);
    }
});

function mostrarAbaPrestacao(aba) {
    estado.abaPrestacao = aba;
    $$('#abas-prestacoes .nav-link').forEach((botao) => {
        botao.classList.toggle('active', botao.dataset.abaPrestacao === aba);
    });
    ['lista', 'abrir', 'lancamentos'].forEach((nome) => {
        $(`#aba-prestacao-${nome}`).classList.toggle('d-none', nome !== aba);
    });
}

$('#btn-nova-prestacao')?.addEventListener('click', () => {
    mostrarAbaPrestacao('abrir');
    $('#prestacao-titulo')?.focus();
});

$('#abas-prestacoes')?.addEventListener('click', (evento) => {
    const botao = evento.target.closest('[data-aba-prestacao]');
    if (botao) {
        mostrarAbaPrestacao(botao.dataset.abaPrestacao);
    }
});

async function carregarPrestacoes() {
    $('#prestacao-data').value = hoje();
    $('#prestacao-data').max = hoje();
    if (!estado.obraId) {
        $('#lista-prestacoes').innerHTML =
            '<p class="tabela-vazia mb-0">Selecione ou cadastre uma obra.</p>';
        $('#detalhe-prestacao').innerHTML =
            '<div class="tabela-vazia mb-0">Selecione uma prestação na aba <strong>Prestações</strong> para ver os lançamentos.</div>';
        $('#paginacao-prestacoes').innerHTML = '';
        return;
    }
    const { itens, total } = await apiPagina(
        `/prestacoes?obraId=${estado.obraId}&pagina=${estado.paginas.prestacoes}&tamanho=20`);
    const mostrarObra = exibirObra();
    $('#lista-prestacoes').innerHTML = itens.length === 0
        ? '<div class="tabela-vazia mb-0">Nenhuma prestação cadastrada. Use <strong>Nova prestação</strong> para começar.</div>'
        : `<div class="list-group list-group-flush">
             ${itens.map((p) => {
                 const aberta = p.status === 'ABERTA';
                 const selecionada = p.id === estado.prestacaoId ? ' selecionada' : '';
                 return `
             <button type="button"
                     class="list-group-item list-group-item-action prestacao-item d-flex align-items-center gap-3 py-3 w-100 text-start${selecionada}"
                     data-prestacao="${p.id}">
               <span class="prestacao-icone"><i class="bi bi-clipboard2-check"></i></span>
               <span class="flex-grow-1">
                 <span class="d-flex flex-wrap align-items-center gap-2">
                   <span class="fw-semibold">${esc(p.titulo)}</span>
                   <span class="badge text-bg-${aberta ? 'success' : 'secondary'}">${aberta ? 'Aberta' : 'Fechada'}</span>
                 </span>
                 <span class="d-flex flex-wrap gap-3 small text-muted mt-1">
                   <span><i class="bi bi-calendar3 me-1"></i>${dataBr(p.dataAbertura)}</span>
                   <span><i class="bi bi-wallet2 me-1"></i>Recebido ${fmt(p.valorRecebido)}</span>
                   ${mostrarObra ? `<span><i class="bi bi-building me-1"></i>${esc(obraDoRegistro(p))}</span>` : ''}
                 </span>
               </span>
               <i class="bi bi-chevron-right text-muted"></i>
             </button>`;
             }).join('')}
           </div>`;
    renderPaginacao('#paginacao-prestacoes', 'prestacoes', total);

    if (estado.prestacaoId) {
        await mostrarPrestacao(estado.prestacaoId);
    } else {
        $('#detalhe-prestacao').innerHTML =
            '<div class="tabela-vazia mb-0">Selecione uma prestação na aba <strong>Prestações</strong> para ver os lançamentos.</div>';
    }
}

$('#lista-prestacoes')?.addEventListener('click', (evento) => {
    const botao = evento.target.closest('[data-prestacao]');
    if (botao) {
        estado.prestacaoId = Number(botao.dataset.prestacao);
        mostrarAbaPrestacao('lancamentos');
        carregarPrestacoes().catch(erro);
    }
});

async function mostrarPrestacao(id) {
    const resumo = await api(`/prestacoes/${id}/resumo`);
    const lista = await api(`/prestacoes?obraId=${estado.obraId}&tamanho=100`);
    const detalhe = lista.find((p) => p.id === id);
    if (!detalhe) {
        $('#detalhe-prestacao').innerHTML = '<p class="text-muted mb-0">Prestação não encontrada.</p>';
        return;
    }
    estado.prestacaoDetalhe = detalhe;
    estado.editando.lancamento = null;

    $('#detalhe-prestacao').innerHTML = `
        <div class="d-flex flex-wrap justify-content-between align-items-start gap-2 mb-3">
            <div>
                <h3 class="h5 mb-1">${esc(detalhe.titulo)}</h3>
                <div class="d-flex flex-wrap align-items-center gap-2 small text-muted">
                    <span class="badge text-bg-${detalhe.status === 'ABERTA' ? 'success' : 'secondary'}">${detalhe.status}</span>
                    <span><i class="bi bi-calendar3 me-1"></i>Abertura em ${dataBr(detalhe.dataAbertura)}</span>
                    ${exibirObra() ? `<span><i class="bi bi-building me-1"></i>${esc(obraDoRegistro(detalhe))}</span>` : ''}
                </div>
            </div>
            <div class="text-nowrap">
                <button class="btn btn-sm btn-outline-dark" id="btn-pdf-prestacao">
                    <i class="bi bi-file-earmark-pdf me-1"></i>PDF</button>
                ${detalhe.status === 'ABERTA'
                    ? '<button class="btn btn-sm btn-success" id="btn-fechar-prestacao"><i class="bi bi-lock me-1"></i>Fechar prestação</button>'
                    : '<button class="btn btn-sm btn-outline-warning" id="btn-reabrir-prestacao"><i class="bi bi-unlock me-1"></i>Reabrir prestação</button>'}
                <button class="btn btn-sm btn-outline-danger" id="btn-excluir-prestacao"
                        title="Excluir prestação">
                    <i class="bi bi-trash me-1"></i>Excluir prestação</button>
            </div>
        </div>

        <div class="row g-2 mb-3">
            <div class="col-md-4"><div class="border rounded-3 bg-white p-3 h-100">
                <div class="d-flex justify-content-between align-items-center small text-muted text-uppercase fw-semibold">
                    <span>Valor recebido</span><i class="bi bi-wallet2 text-primary"></i></div>
                <div class="h5 mb-0 mt-1">${fmt(resumo.recebido)}</div></div></div>
            <div class="col-md-4"><div class="border rounded-3 bg-white p-3 h-100">
                <div class="d-flex justify-content-between align-items-center small text-muted text-uppercase fw-semibold">
                    <span>Total gasto</span><i class="bi bi-receipt text-danger"></i></div>
                <div class="h5 mb-0 mt-1">${fmt(resumo.despesas)}</div></div></div>
            <div class="col-md-4"><div class="border rounded-3 bg-white p-3 h-100">
                <div class="d-flex justify-content-between align-items-center small text-muted text-uppercase fw-semibold">
                    <span>${Number(resumo.saldo) < 0 ? 'Valor a Reembolsar' : 'Saldo disponível'}</span>
                    <i class="bi ${Number(resumo.saldo) < 0
                        ? 'bi-arrow-down-circle text-danger'
                        : 'bi-arrow-up-circle text-success'}"></i></div>
                <div class="h5 mb-0 mt-1 ${Number(resumo.saldo) < 0 ? 'text-danger' : 'text-success'}">${fmt(Math.abs(Number(resumo.saldo)))}</div></div></div>
        </div>
        ${Number(resumo.saldo) < 0
            ? '<div class="alert alert-warning py-2 small">Atenção: as despesas ultrapassaram o valor recebido.</div>'
            : ''}

        ${detalhe.status === 'ABERTA' ? `
        <div class="card mb-3">
          <div class="card-header bg-white">
            <h4 class="h6 mb-0"><i class="bi bi-pencil-square me-1"></i>Dados da prestação</h4>
          </div>
          <div class="card-body">
          <form id="form-editar-prestacao" class="row g-2 align-items-end">
            <div class="col-md-5">
              <label class="form-label small">Título</label>
              <input class="form-control form-control-sm" id="prestacao-edit-titulo" required>
            </div>
            <div class="col-md-3">
              <label class="form-label small">Data de abertura</label>
              <input type="date" class="form-control form-control-sm" id="prestacao-edit-data" required>
            </div>
            <div class="col-md-2">
              <label class="form-label small">Valor recebido</label>
              <div class="input-group input-group-sm">
                <span class="input-group-text">R$</span>
                <input type="text" inputmode="decimal" class="form-control"
                       id="prestacao-edit-valor" data-moeda placeholder="0,00">
              </div>
            </div>
            <div class="col-md-2 text-end">
              <button class="btn btn-sm btn-primary"><i class="bi bi-check2 me-1"></i>Salvar</button>
            </div>
          </form>
          </div>
        </div>` : ''}

        <div class="card mb-3">
          <div class="card-header bg-white d-flex flex-wrap justify-content-between align-items-center gap-2">
            <h4 class="h6 mb-0"><i class="bi bi-list-check me-1"></i>Lançamentos</h4>
            <span class="badge text-bg-light border">${detalhe.lancamentos.length}
              ${detalhe.lancamentos.length === 1 ? 'item' : 'itens'}</span>
          </div>
          <div class="table-responsive">
            <table class="table table-hover align-middle mb-0">
              <thead><tr><th>#</th><th>Descrição</th><th>Categoria</th><th>Data</th><th class="text-end">Valor</th><th>Anexo</th><th class="text-end">Ações</th></tr></thead>
              <tbody>${detalhe.lancamentos.length === 0
                  ? vazio(7, 'Nenhum lançamento. Use o formulário abaixo para adicionar a primeira despesa.')
                  : detalhe.lancamentos.map((l) => `
                <tr>
                  <td class="text-muted">${l.numero}</td>
                  <td class="fw-semibold">${esc(l.descricao)}</td>
                  <td><span class="badge text-bg-light border fw-normal">${esc(l.categoriaNome || rotuloCategoriaDespesa(l.categoria))}</span></td>
                  <td class="text-nowrap">${dataBr(l.data)}</td>
                  <td class="text-end text-nowrap fw-semibold">${fmt(l.valor)}</td>
                  <td>${l.anexoCaminho
                      ? (String(l.anexoTipo || '').startsWith('image/')
                          ? `<a href="/api/prestacoes/${id}/lancamentos/${l.numero}/anexo"
                                target="_blank" rel="noopener" title="Abrir comprovante">
                               <img class="miniatura"
                                    src="/api/prestacoes/${id}/lancamentos/${l.numero}/anexo"
                                    alt="Anexo do lançamento ${l.numero}"></a>`
                          : `<a href="/api/prestacoes/${id}/lancamentos/${l.numero}/anexo"
                                target="_blank" rel="noopener" class="btn btn-sm btn-outline-secondary py-0">
                               <i class="bi bi-file-earmark-text me-1"></i>Ver</a>`)
                      : '<span class="text-muted">—</span>'}</td>
                  <td class="text-end">
                    ${detalhe.status === 'ABERTA' ? `
                      <div class="d-inline-flex flex-wrap gap-1 justify-content-end">
                        <button class="btn btn-sm btn-outline-secondary" data-editar-lancamento="${l.numero}" data-prestacao="${id}"
                                title="Editar lançamento">
                          <i class="bi bi-pencil-square me-1"></i>Editar</button>
                        <button class="btn btn-sm btn-outline-secondary" data-anexo-lancamento="${l.numero}" data-prestacao="${id}"
                                title="Enviar anexo">
                          <i class="bi bi-paperclip me-1"></i>Anexo</button>
                        <button class="btn btn-sm btn-outline-secondary" data-camera-lancamento="${l.numero}" data-prestacao="${id}"
                                title="Tirar foto do comprovante">
                          <i class="bi bi-camera me-1"></i>Foto</button>
                        ${l.anexoCaminho
                          ? `<button class="btn btn-sm btn-outline-danger" data-remover-anexo-lancamento="${l.numero}"
                                     data-prestacao="${id}" title="Remover anexo">
                               <i class="bi bi-x-circle me-1"></i>Remover anexo</button>` : ''}
                        <button class="btn btn-sm btn-outline-danger" data-excluir-lancamento="${l.numero}" data-prestacao="${id}"
                                title="Excluir lançamento" aria-label="Excluir lançamento"><i class="bi bi-trash"></i></button>
                      </div>` : ''}
                  </td>
                </tr>`).join('')}</tbody>
              ${detalhe.lancamentos.length === 0 ? '' : `<tfoot><tr>
                <th colspan="4" class="text-end">Total das despesas</th>
                <th class="text-end text-nowrap">${fmt(resumo.despesas)}</th>
                <th colspan="2"></th>
              </tr></tfoot>`}
            </table>
          </div>
        </div>

        ${detalhe.status === 'ABERTA' ? `
        <div class="card">
          <div class="card-header bg-white d-flex flex-wrap justify-content-between align-items-center gap-2">
            <h4 class="h6 mb-0" id="titulo-form-lancamento"><i class="bi bi-plus-circle me-1"></i>Nova despesa</h4>
            ${podeGerenciarCategorias()
                ? '<button type="button" class="btn btn-sm btn-outline-secondary" id="btn-gerenciar-categorias"><i class="bi bi-tags me-1"></i>Categorias</button>'
                : ''}
          </div>
          <div class="card-body">
            <form id="form-lancamento" class="row g-2 align-items-end">
              <div class="col-12 col-md-5">
                <label class="form-label small">Descrição</label>
                <input class="form-control form-control-sm" id="lanc-descricao"
                       placeholder="Ex.: cimento, passagem, alimentação..." required>
              </div>
              <div class="col-6 col-md-3">
                <label class="form-label small">Categoria</label>
                <select class="form-select form-select-sm" id="lanc-categoria">
                  ${opcoesCategoriaDespesa()}
                </select>
              </div>
              <div class="col-6 col-md-2">
                <label class="form-label small">Data</label>
                <input type="date" class="form-control form-control-sm" id="lanc-data" required>
              </div>
              <div class="col-6 col-md-2">
                <label class="form-label small">Valor</label>
                <input type="text" inputmode="decimal" class="form-control form-control-sm" id="lanc-valor"
                       data-moeda placeholder="0,00" required>
              </div>
              <div class="col-12 col-md-8">
                <label class="form-label small">Cupom (opcional)</label>
                <input type="file" class="form-control form-control-sm" id="lanc-anexo" accept=".jpg,.jpeg,.png,.pdf">
                <div class="form-text">Foto ou PDF do comprovante.</div>
              </div>
              <div class="col-12 col-md-4 text-end">
                <button type="button" class="btn btn-sm btn-outline-secondary d-none"
                        id="btn-cancelar-edicao-lancamento"><i class="bi bi-x-lg me-1"></i>Cancelar</button>
                <button class="btn btn-sm btn-primary" id="btn-lancamento">
                  <i class="bi bi-plus-circle me-1"></i>Lançar</button>
              </div>
            </form>
          </div>
        </div>` : ''}
    `;

    const pdf = $('#btn-pdf-prestacao');
    if (pdf) {
        pdf.addEventListener('click', () => abrirPdf(`/prestacoes/${id}/pdf`));
    }

    const fechar = $('#btn-fechar-prestacao');
    if (fechar) {
        fechar.addEventListener('click', async () => {
            if (!confirm('Fechar a prestação? Ela ficará somente leitura e gerará os gastos.')) return;
            try {
                await api(`/prestacoes/${id}/fechar`, { method: 'POST' });
                notificar('Prestação fechada e gastos gerados.');
                await carregarPrestacoes();
            } catch (e) {
                erro(e);
            }
        });
    }

    const reabrir = $('#btn-reabrir-prestacao');
    if (reabrir) {
        reabrir.addEventListener('click', async () => {
            if (!confirm('Reabrir esta prestação? Os gastos gerados serão removidos.')) return;
            try {
                await api(`/prestacoes/${id}/reabrir`, { method: 'POST' });
                notificar('Prestação reaberta.');
                await carregarPrestacoes();
            } catch (e) {
                erro(e);
            }
        });
    }

    const excluirPrestacao = $('#btn-excluir-prestacao');
    if (excluirPrestacao) {
        excluirPrestacao.addEventListener('click', async () => {
            const aviso = detalhe.lancamentos.length > 0
                ? ` Excluir também os ${detalhe.lancamentos.length} lançamento(s) da prestação?`
                : '';
            if (!confirm(`Excluir a prestação "${detalhe.titulo}"?${aviso} Esta ação não pode ser desfeita.`)) return;
            try {
                await api(`/prestacoes/${id}`, { method: 'DELETE' });
                estado.prestacaoId = null;
                estado.prestacaoDetalhe = null;
                notificar('Prestação excluída.');
                mostrarAbaPrestacao('lista');
                await carregarPrestacoes();
            } catch (e) {
                erro(e);
            }
        });
    }

    const formEditar = $('#form-editar-prestacao');
    if (formEditar) {
        $('#prestacao-edit-titulo').value = detalhe.titulo;
        $('#prestacao-edit-data').value = detalhe.dataAbertura;
        $('#prestacao-edit-data').max = hoje();
        $('#prestacao-edit-valor').value = formatarValorInput(detalhe.valorRecebido);
        formEditar.addEventListener('submit', async (evento) => {
            evento.preventDefault();
            try {
                const valor = numeroValor('#prestacao-edit-valor') ?? 0;
                if (!$('#prestacao-edit-data').value || $('#prestacao-edit-data').value > hoje()) {
                    notificar('A data de abertura não pode ser futura.', 'warning');
                    return;
                }
                if (valor < 0) {
                    notificar('Informe um valor recebido válido.', 'warning');
                    return;
                }
                await api(`/prestacoes/${id}`, {
                    method: 'PUT',
                    body: JSON.stringify({
                        titulo: $('#prestacao-edit-titulo').value.trim(),
                        dataAbertura: $('#prestacao-edit-data').value,
                        valorRecebido: valor
                    })
                });
                notificar('Prestação atualizada.');
                await carregarPrestacoes();
            } catch (e) {
                erro(e);
            }
        });
    }

    const form = $('#form-lancamento');
    if (form) {
        $('#lanc-data').value = hoje();
        $('#lanc-data').max = hoje();
        $('#btn-cancelar-edicao-lancamento')?.addEventListener('click', limparFormLancamento);
        $('#btn-gerenciar-categorias')?.addEventListener('click', abrirModalCategorias);
        form.addEventListener('submit', async (evento) => {
            evento.preventDefault();
            try {
                const valor = numeroValor('#lanc-valor');
                if (valor === null || valor <= 0) {
                    notificar('Informe um valor válido.', 'warning');
                    return;
                }
                if ($('#lanc-data').value > hoje()) {
                    notificar('A despesa não pode ter data futura.', 'warning');
                    return;
                }
                const categoriaSelecionada = $('#lanc-categoria').value;
                const categoriaCustom = categoriaSelecionada.startsWith('CUSTOM:')
                    ? categoriaSelecionada.substring('CUSTOM:'.length)
                    : null;
                const editando = estado.editando.lancamento;
                const corpo = {
                    descricao: $('#lanc-descricao').value.trim(),
                    data: $('#lanc-data').value,
                    valor,
                    categoria: categoriaCustom ? 'OUTRO' : categoriaSelecionada,
                    categoriaNome: categoriaCustom
                };
                let numeroLancamento;
                if (editando) {
                    await api(`/prestacoes/${id}/lancamentos/${editando}`, {
                        method: 'PUT',
                        body: JSON.stringify(corpo)
                    });
                    numeroLancamento = editando;
                } else {
                    const lancamento = await api(`/prestacoes/${id}/lancamentos`, {
                        method: 'POST',
                        body: JSON.stringify(corpo)
                    });
                    numeroLancamento = lancamento.numero;
                }
                const cupom = $('#lanc-anexo').files[0];
                let falhaCupom = null;
                if (cupom) {
                    try {
                        await enviarArquivo(
                            `/prestacoes/${id}/lancamentos/${numeroLancamento}/anexo`, cupom);
                    } catch (e) {
                        falhaCupom = e;
                    }
                }
                const acao = editando ? 'atualizada' : 'lançada';
                limparFormLancamento();
                await carregarPrestacoes();
                if (falhaCupom) {
                    notificar(`Despesa ${acao}, mas o cupom não foi enviado: ${falhaCupom.message}`, 'warning');
                } else {
                    notificar(`Despesa ${acao}.`);
                }
            } catch (e) {
                erro(e);
            }
        });
    }
}

function editarLancamento(lancamento) {
    estado.editando.lancamento = lancamento.numero;
    $('#lanc-descricao').value = lancamento.descricao;
    const select = $('#lanc-categoria');
    const valorCategoria = lancamento.categoriaNome
        ? `CUSTOM:${lancamento.categoriaNome}`
        : (lancamento.categoria || 'OUTRO');
    if (lancamento.categoriaNome
            && !Array.from(select.options).some((opcao) => opcao.value === valorCategoria)) {
        const opcao = document.createElement('option');
        opcao.value = valorCategoria;
        opcao.textContent = lancamento.categoriaNome;
        select.append(opcao);
    }
    select.value = valorCategoria;
    $('#lanc-data').value = lancamento.data;
    $('#lanc-valor').value = formatarValorInput(lancamento.valor);
    $('#lanc-anexo').value = '';
    $('#titulo-form-lancamento').innerHTML = '<i class="bi bi-pencil-square me-1"></i>Editar despesa';
    $('#btn-lancamento').innerHTML = '<i class="bi bi-check2 me-1"></i>Salvar alterações';
    $('#btn-cancelar-edicao-lancamento').classList.remove('d-none');
    $('#form-lancamento').scrollIntoView({ behavior: 'smooth', block: 'center' });
    $('#lanc-descricao').focus();
}

function limparFormLancamento() {
    estado.editando.lancamento = null;
    $('#lanc-descricao').value = '';
    $('#lanc-categoria').value = 'ALIMENTACAO';
    $('#lanc-data').value = hoje();
    $('#lanc-valor').value = '';
    $('#lanc-anexo').value = '';
    $('#titulo-form-lancamento').innerHTML = '<i class="bi bi-plus-circle me-1"></i>Nova despesa';
    $('#btn-lancamento').innerHTML = '<i class="bi bi-plus-circle me-1"></i>Lançar';
    $('#btn-cancelar-edicao-lancamento').classList.add('d-none');
}

document.addEventListener('change', async (evento) => {
    if (evento.target.id !== 'lanc-categoria' || evento.target.value !== '__NOVA__') {
        return;
    }
    const nome = prompt('Nome da nova categoria:');
    if (!nome || !nome.trim()) {
        evento.target.value = 'OUTRO';
        return;
    }
    try {
        const nova = await criarCategoriaDespesa(nome.trim());
        const select = $('#lanc-categoria');
        if (select) {
            select.value = `CUSTOM:${nova.nome}`;
        }
        notificar('Categoria cadastrada.');
    } catch (e) {
        erro(e);
    }
});

$('#lista-categorias')?.addEventListener('click', async (evento) => {
    const editar = evento.target.closest('[data-editar-categoria]');
    const excluir = evento.target.closest('[data-excluir-categoria]');
    if (!editar && !excluir) return;
    const botao = editar || excluir;
    const id = Number(botao.dataset.editarCategoria || botao.dataset.excluirCategoria);
    const categoria = estado.categoriasDespesa.find((item) => item.id === id);
    if (!categoria) return;
    try {
        if (editar) {
            const nome = prompt('Novo nome da categoria:', categoria.nome);
            if (nome === null) return;
            const limpo = nome.trim();
            if (!limpo) {
                notificar('Informe o nome da categoria.', 'warning');
                return;
            }
            const selecionada = $('#lanc-categoria')?.value;
            const atualizada = await api(`/categorias-despesa/${categoria.id}`, {
                method: 'PUT',
                body: JSON.stringify({ nome: limpo })
            });
            await recarregarCategorias();
            const select = $('#lanc-categoria');
            if (select && selecionada === `CUSTOM:${categoria.nome}`) {
                select.value = `CUSTOM:${atualizada.nome}`;
            }
            renderCategorias();
            notificar('Categoria atualizada.');
        }
        if (excluir) {
            if (!confirm(`Remover a categoria "${categoria.nome}"?`)) return;
            const selecionada = $('#lanc-categoria')?.value;
            await api(`/categorias-despesa/${categoria.id}`, { method: 'DELETE' });
            await recarregarCategorias();
            const select = $('#lanc-categoria');
            if (select && selecionada === `CUSTOM:${categoria.nome}`) {
                select.value = 'OUTRO';
            }
            renderCategorias();
            notificar('Categoria removida.');
        }
    } catch (e) {
        erro(e);
    }
});

$('#btn-nova-categoria')?.addEventListener('click', async () => {
    const nome = prompt('Nome da nova categoria:');
    if (nome === null) return;
    const limpo = nome.trim();
    if (!limpo) {
        notificar('Informe o nome da categoria.', 'warning');
        return;
    }
    try {
        await criarCategoriaDespesa(limpo);
        notificar('Categoria cadastrada.');
    } catch (e) {
        erro(e);
    }
});

$('#detalhe-prestacao')?.addEventListener('click', async (evento) => {
    const editar = evento.target.closest('[data-editar-lancamento]');
    const excluir = evento.target.closest('[data-excluir-lancamento]');
    const anexo = evento.target.closest('[data-anexo-lancamento]');
    const removerAnexo = evento.target.closest('[data-remover-anexo-lancamento]');
    const camera = evento.target.closest('[data-camera-lancamento]');
    try {
        if (removerAnexo) {
            if (!confirm('Remover o anexo deste lançamento?')) return;
            await api(`/prestacoes/${removerAnexo.dataset.prestacao}/lancamentos/`
                + `${removerAnexo.dataset.removerAnexoLancamento}/anexo`, { method: 'DELETE' });
            notificar('Anexo removido.');
            await carregarPrestacoes();
            return;
        }
        if (editar) {
            const numero = Number(editar.dataset.editarLancamento);
            const lancamento = estado.prestacaoDetalhe?.lancamentos
                .find((l) => l.numero === numero);
            if (lancamento) {
                editarLancamento(lancamento);
            }
        }
        if (excluir) {
            if (!confirm('Excluir este lançamento? A numeração será reorganizada.')) return;
            await api(`/prestacoes/${excluir.dataset.prestacao}/lancamentos/${excluir.dataset.excluirLancamento}`,
                { method: 'DELETE' });
            notificar('Lançamento excluído.');
            await carregarPrestacoes();
        }
        if (anexo) {
            escolherArquivo(false, async (arquivo) => {
                try {
                    await enviarArquivo(
                        `/prestacoes/${anexo.dataset.prestacao}/lancamentos/${anexo.dataset.anexoLancamento}/anexo`,
                        arquivo);
                    notificar('Anexo enviado.');
                    await carregarPrestacoes();
                } catch (e) {
                    erro(e);
                }
            });
        }
        if (camera) {
            escolherArquivo(true, async (arquivo) => {
                try {
                    await enviarArquivo(
                        `/prestacoes/${camera.dataset.prestacao}/lancamentos/${camera.dataset.cameraLancamento}/anexo`,
                        arquivo);
                    notificar('Foto enviada.');
                    await carregarPrestacoes();
                } catch (e) {
                    erro(e);
                }
            });
        }
    } catch (e) {
        erro(e);
    }
});

/* --------------------------------------------------------- ferramentas --- */

$('#btn-pdf-ferramentas')?.addEventListener('click', () => {
    if (!estado.obraId) {
        notificar('Selecione uma obra.', 'warning');
        return;
    }
    abrirPdf(`/obras/${estado.obraId}/ferramentas/pdf`).catch(erro);
});

$('#form-ferramenta')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    try {
        if (!estado.obraId) {
            notificar('Selecione ou cadastre uma obra antes de cadastrar a ferramenta.', 'warning');
            return;
        }
        const nome = $('#ferramenta-nome').value.trim();
        if (!nome) {
            notificar('Informe o nome da ferramenta.', 'warning');
            return;
        }
        const quantidade = Number($('#ferramenta-quantidade').value || 0);
        if (!Number.isInteger(quantidade) || quantidade < 0) {
            notificar('Informe uma quantidade válida.', 'warning');
            return;
        }
        const unidade = $('#ferramenta-unidade').value.trim() || 'UN';
        const observacao = $('#ferramenta-observacao').value.trim() || null;
        const editando = estado.editando.ferramenta;
        const ferramenta = editando
            ? await api(`/ferramentas/${editando}`, {
                method: 'PUT',
                body: JSON.stringify({ nome, unidade, observacao })
            })
            : await api('/ferramentas', {
                method: 'POST',
                body: JSON.stringify({ nome, unidade, observacao })
            });
        await api(`/ferramentas/${ferramenta.id}/obras/${estado.obraId}?quantidade=${quantidade}`,
            { method: 'PUT' });
        notificar(editando ? 'Ferramenta atualizada.' : 'Ferramenta cadastrada.');
        limparFormFerramenta();
        await carregarFerramentas();
    } catch (e) {
        erro(e);
    }
});

function editarFerramenta(ferramenta) {
    estado.editando.ferramenta = ferramenta.id;
    $('#ferramenta-nome').value = ferramenta.nome;
    $('#ferramenta-quantidade').value = ferramenta.quantidadeNaObra;
    $('#ferramenta-unidade').value = ferramenta.unidade || 'UN';
    $('#ferramenta-observacao').value = ferramenta.observacao || '';
    $('#titulo-form-ferramenta').innerHTML = '<i class="bi bi-pencil-square me-1"></i>Editar ferramenta';
    $('#btn-ferramenta').innerHTML = '<i class="bi bi-check2 me-1"></i>Salvar alterações';
    $('#campo-cancelar-ferramenta').classList.remove('d-none');
    $('#form-ferramenta').scrollIntoView({ behavior: 'smooth', block: 'center' });
}

function limparFormFerramenta() {
    estado.editando.ferramenta = null;
    $('#ferramenta-nome').value = '';
    $('#ferramenta-quantidade').value = '';
    $('#ferramenta-unidade').value = 'UN';
    $('#ferramenta-observacao').value = '';
    $('#titulo-form-ferramenta').innerHTML = '<i class="bi bi-plus-circle me-1"></i>Nova ferramenta';
    $('#btn-ferramenta').innerHTML = '<i class="bi bi-check2-circle me-1"></i>Cadastrar';
    $('#campo-cancelar-ferramenta').classList.add('d-none');
}

$('#btn-cancelar-edicao-ferramenta')?.addEventListener('click', limparFormFerramenta);

async function carregarFerramentas() {
    if (!estado.obraId) {
        $('#lista-ferramentas').innerHTML =
            '<p class="tabela-vazia mb-0">Selecione ou cadastre uma obra.</p>';
        return;
    }
    const ferramentas = await api(`/obras/${estado.obraId}/ferramentas`);
    const mostrarObra = exibirObra();
    $('#lista-ferramentas').innerHTML = ferramentas.length === 0
        ? '<p class="tabela-vazia mb-0">Nenhuma ferramenta cadastrada.</p>'
        : `<table class="table table-sm align-middle">
             <thead><tr><th>#</th><th>Ferramenta</th>${mostrarObra ? '<th>Obra</th>' : ''}<th>Quantidade</th><th>Unidade</th><th>Observação</th><th class="text-end">Ações</th></tr></thead>
             <tbody>${ferramentas.map((f, i) => `
               <tr>
                 <td>${i + 1}</td>
                 <td>${esc(f.nome)}</td>
                 ${mostrarObra ? `<td>${esc(nomeObra(estado.obraId))}</td>` : ''}
                 <td>${f.quantidadeNaObra}</td>
                 <td>${esc(f.unidade || 'UN')}</td>
                 <td>${esc(f.observacao || '—')}</td>
                 <td class="text-end text-nowrap">
                   <button class="btn btn-sm btn-outline-secondary" data-editar-ferramenta="${f.id}">
                     <i class="bi bi-pencil-square me-1"></i>Editar</button>
                   <button class="btn btn-sm btn-outline-danger" data-excluir-ferramenta="${f.id}">
                     <i class="bi bi-trash me-1"></i>Excluir</button>
                 </td>
               </tr>`).join('')}</tbody>
           </table>`;
}

$('#lista-ferramentas')?.addEventListener('click', async (evento) => {
    const editar = evento.target.closest('[data-editar-ferramenta]');
    const excluir = evento.target.closest('[data-excluir-ferramenta]');
    try {
        if (editar) {
            const lista = await api(`/obras/${estado.obraId}/ferramentas`);
            const ferramenta = lista.find((f) => f.id === Number(editar.dataset.editarFerramenta));
            if (ferramenta) {
                editarFerramenta(ferramenta);
            }
        }
        if (excluir) {
            if (!confirm('Excluir esta ferramenta? A quantidade em todas as obras será removida.')) return;
            const id = Number(excluir.dataset.excluirFerramenta);
            await api(`/ferramentas/${id}`, { method: 'DELETE' });
            notificar('Ferramenta excluída.');
            if (estado.editando.ferramenta === id) {
                limparFormFerramenta();
            }
            await carregarFerramentas();
        }
    } catch (e) {
        erro(e);
    }
});

/* ------------------------------------------------------------- locações -- */

function somarDias(dataIso, dias) {
    const data = new Date(`${dataIso}T12:00:00`);
    data.setDate(data.getDate() + dias);
    return isoLocal(data);
}


$('#btn-pdf-locacoes')?.addEventListener('click', () => {
    if (!estado.obraId) {
        notificar('Selecione uma obra.', 'warning');
        return;
    }
    abrirPdf(`/obras/${estado.obraId}/locacoes/pdf`).catch(erro);
});

$('#form-locacao')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    try {
        if (!estado.obraId) {
            notificar('Selecione ou cadastre uma obra antes de registrar a locação.', 'warning');
            return;
        }
        const fornecedorId = Number($('#locacao-fornecedor').value);
        if (!fornecedorId) {
            notificar('Selecione o fornecedor da locação.', 'warning');
            return;
        }
        const descricao = $('#locacao-descricao').value.trim();
        if (!descricao) {
            notificar('Informe a descrição do equipamento.', 'warning');
            return;
        }
        const quantidade = Number($('#locacao-quantidade').value);
        if (!Number.isFinite(quantidade) || quantidade <= 0) {
            notificar('Informe uma quantidade maior que zero.', 'warning');
            return;
        }
        const valor = numeroValor('#locacao-valor');
        if (valor === null || valor <= 0) {
            notificar('Informe o valor da locação.', 'warning');
            return;
        }
        const inicio = $('#locacao-inicio').value;
        const vencimento = $('#locacao-vencimento').value;
        if (!inicio || !vencimento) {
            notificar('Informe as datas de início e de vencimento.', 'warning');
            return;
        }
        if (vencimento < inicio) {
            notificar('A data de vencimento não pode ser anterior à data de início.', 'warning');
            return;
        }
        const corpo = {
            obraId: estado.obraId,
            fornecedorId,
            descricao,
            quantidade,
            unidade: $('#locacao-unidade').value.trim() || 'UN',
            valor,
            recorrencia: $('#locacao-recorrencia').value,
            dataInicio: inicio,
            dataVencimento: vencimento
        };
        const editando = estado.editando.locacao;
        if (editando) {
            await api(`/locacoes/${editando}`, { method: 'PUT', body: JSON.stringify(corpo) });
        } else {
            await api('/locacoes', { method: 'POST', body: JSON.stringify(corpo) });
        }
        notificar(editando ? 'Locação atualizada.' : 'Locação cadastrada.');
        limparFormLocacao();
        await carregarLocacoes();
    } catch (e) {
        erro(e);
    }
});

function editarLocacao(locacao) {
    estado.editando.locacao = locacao.id;
    $('#locacao-fornecedor').value = String(locacao.fornecedorId);
    $('#locacao-descricao').value = locacao.descricao;
    $('#locacao-quantidade').value = locacao.quantidade;
    $('#locacao-unidade').value = locacao.unidade || 'UN';
    $('#locacao-valor').value = formatarValorInput(locacao.valor);
    $('#locacao-recorrencia').value = locacao.recorrencia || 'MENSAL';
    $('#locacao-inicio').value = locacao.dataInicio;
    $('#locacao-vencimento').value = locacao.dataVencimento;
    $('#titulo-form-locacao').innerHTML = '<i class="bi bi-pencil-square me-1"></i>Editar locação';
    $('#btn-locacao').innerHTML = '<i class="bi bi-check2 me-1"></i>Salvar alterações';
    $('#btn-cancelar-edicao-locacao').classList.remove('d-none');
    $('#form-locacao').scrollIntoView({ behavior: 'smooth', block: 'center' });
    $('#locacao-descricao').focus();
}

function limparFormLocacao() {
    estado.editando.locacao = null;
    $('#locacao-descricao').value = '';
    $('#locacao-quantidade').value = '';
    $('#locacao-unidade').value = 'UN';
    $('#locacao-valor').value = '';
    $('#locacao-recorrencia').value = 'MENSAL';
    $('#locacao-inicio').value = hoje();
    $('#locacao-vencimento').value = somarDias(hoje(), 30);
    $('#titulo-form-locacao').innerHTML = '<i class="bi bi-plus-circle me-1"></i>Nova locação';
    $('#btn-locacao').innerHTML = '<i class="bi bi-check2-circle me-1"></i>Cadastrar locação';
    $('#btn-cancelar-edicao-locacao').classList.add('d-none');
}

$('#btn-cancelar-edicao-locacao')?.addEventListener('click', limparFormLocacao);

async function carregarLocacoes() {
    if (!$('#locacao-inicio').value) {
        $('#locacao-inicio').value = hoje();
    }
    if (!$('#locacao-vencimento').value) {
        $('#locacao-vencimento').value = somarDias(hoje(), 30);
    }
    if (!estado.obraId) {
        $('#lista-locacoes').innerHTML =
            '<p class="tabela-vazia mb-0">Selecione ou cadastre uma obra.</p>';
        $('#locacoes-contagem').textContent = '';
        return;
    }
    const locacoes = await api(`/obras/${estado.obraId}/locacoes`);
    const mostrarObra = exibirObra();
    $('#locacoes-contagem').textContent = `${locacoes.length} registro(s)`;
    if (locacoes.length === 0) {
        $('#lista-locacoes').innerHTML =
            '<p class="tabela-vazia mb-0">Nenhuma locação registrada para esta obra.</p>';
        return;
    }
    $('#lista-locacoes').innerHTML = `
        <table class="table table-sm table-hover align-middle">
          <thead><tr>
            ${mostrarObra ? '<th>Obra</th>' : ''}<th>Fornecedor</th><th>Equipamento</th><th>Quantidade</th>
            <th>Valor</th><th>Recorrência</th><th>Início</th><th>Vencimento</th>
            <th>Status</th>
            <th class="text-end">Ações</th>
          </tr></thead>
          <tbody>${locacoes.map((l) => {
            const status = l.status === 'PAGO'
                ? '<span class="badge text-bg-success">Pago</span>'
                : l.status === 'ENVIADA_PAGAMENTO'
                ? '<span class="badge text-bg-info">Enviada para pagamento</span>'
                : l.status === 'ENCERRADA'
                ? '<span class="badge text-bg-secondary">Encerrada</span>'
                : `<select class="form-select form-select-sm status-locacao status-pendente"
                          data-status-locacao="${l.id}" aria-label="Status da locação ${esc(l.descricao)}">
                     <option value="PENDENTE" selected>Pendente</option>
                     <option value="ENVIAR_PAGAMENTO">Enviar para pagamento</option>
                   </select>`;
            return `
              <tr>
                ${mostrarObra ? `<td>${esc(nomeObra(estado.obraId))}</td>` : ''}
                <td>${esc(l.fornecedorNome)}</td>
                <td>${esc(l.descricao)}</td>
                <td>${Number(l.quantidade).toLocaleString('pt-BR')} ${esc(l.unidade || 'UN')}</td>
                <td>${fmt(l.valor)}</td>
                <td>${esc(ROTULOS_RECORRENCIA[l.recorrencia] || l.recorrencia || '—')}</td>
                <td>${dataBr(l.dataInicio)}</td>
                <td>${dataBr(l.dataVencimento)}</td>
                <td>${status}</td>
                <td class="text-end text-nowrap">
                  ${l.status === 'PENDENTE'
                    ? `<button class="btn btn-sm btn-outline-secondary" data-editar-locacao="${l.id}">
                         <i class="bi bi-pencil-square me-1"></i>Editar</button>
                       <button class="btn btn-sm btn-outline-warning" data-encerrar-locacao="${l.id}">
                         <i class="bi bi-check2-circle me-1"></i>Pagar e encerrar</button>
                       <button class="btn btn-sm btn-outline-danger" data-excluir-locacao="${l.id}">
                         <i class="bi bi-trash me-1"></i>Excluir</button>`
                    : l.status === 'ENCERRADA'
                    ? `<button class="btn btn-sm btn-outline-success" data-reabrir-locacao="${l.id}">
                         <i class="bi bi-arrow-counterclockwise me-1"></i>Reabrir</button>
                       <button class="btn btn-sm btn-outline-danger" data-excluir-locacao="${l.id}">
                         <i class="bi bi-trash me-1"></i>Excluir</button>`
                    : l.status === 'ENVIADA_PAGAMENTO'
                    ? '<span class="text-muted small">Aguardando aprovação/pagamento</span>'
                    : '<span class="text-muted small">Pago</span>'}
                </td>
              </tr>`;
          }).join('')}</tbody>
        </table>`;
}

$('#lista-locacoes')?.addEventListener('change', async (evento) => {
    const select = evento.target.closest('[data-status-locacao]');
    if (!select) return;
    const status = select.value;
    if (status !== 'ENVIAR_PAGAMENTO') return;
    const id = Number(select.dataset.statusLocacao);
    if (!confirm('Enviar esta locação para pagamento? Será criada uma solicitação de pagamento com os dados do fornecedor.')) {
        await carregarLocacoes();
        return;
    }
    try {
        await api(`/locacoes/${id}/enviar-pagamento`, { method: 'PATCH' });
        notificar('Locação enviada para pagamento. Solicitação criada.');
        await carregarLocacoes();
    } catch (e) {
        erro(e);
        await carregarLocacoes();
    }
});

$('#lista-locacoes')?.addEventListener('click', async (evento) => {
    const editar = evento.target.closest('[data-editar-locacao]');
    const excluir = evento.target.closest('[data-excluir-locacao]');
    const encerrar = evento.target.closest('[data-encerrar-locacao]');
    const reabrir = evento.target.closest('[data-reabrir-locacao]');
    try {
        if (encerrar) {
            if (!confirm('Pagar e encerrar esta locação? O valor será lançado nos gastos e nenhum novo registro será gerado.')) return;
            await api(`/locacoes/${encerrar.dataset.encerrarLocacao}/encerrar`, { method: 'PATCH' });
            notificar('Locação paga e encerrada. Gasto lançado e recorrência interrompida.');
            await carregarLocacoes();
            return;
        }
        if (reabrir) {
            await api(`/locacoes/${reabrir.dataset.reabrirLocacao}/reabrir`, { method: 'PATCH' });
            notificar('Locação reaberta.');
            await carregarLocacoes();
            return;
        }
        if (editar) {
            const locacoes = await api(`/obras/${estado.obraId}/locacoes`);
            const locacao = locacoes.find((l) => l.id === Number(editar.dataset.editarLocacao));
            if (locacao) {
                editarLocacao(locacao);
            }
        }
        if (excluir) {
            if (!confirm('Excluir esta locação?')) return;
            const id = Number(excluir.dataset.excluirLocacao);
            await api(`/locacoes/${id}`, { method: 'DELETE' });
            notificar('Locação excluída.');
            if (estado.editando.locacao === id) {
                limparFormLocacao();
            }
            await carregarLocacoes();
        }
    } catch (e) {
        erro(e);
    }
});

/* ------------------------------------------------------------ cadastros -- */

async function carregarObras() {
    const parametros = new URLSearchParams({
        todos: 'true',
        pagina: String(estado.paginas.obras),
        tamanho: '20'
    });
    const { itens, total } = await apiPagina(`/obras?${parametros}`);
    $('#lista-obras').innerHTML = itens.length === 0
        ? '<p class="tabela-vazia mb-0">Nenhuma obra cadastrada.</p>'
        : `<table class="table table-sm align-middle">
             <thead><tr><th>Nome</th><th>Endereço</th><th>Status</th><th class="text-end">Ações</th></tr></thead>
             <tbody>${itens.map((o) => `
               <tr>
                 <td>${esc(o.nome)}</td>
                 <td>${esc(o.endereco || '—')}</td>
                 <td><span class="badge ${o.status === 'ATIVA' ? 'text-bg-success' : 'text-bg-secondary'}">${o.status === 'ATIVA' ? 'Ativa' : 'Inativa'}</span></td>
                 <td class="text-end text-nowrap">
                   ${podeGerenciar('OBRAS')
                    ? `<button class="btn btn-sm btn-outline-secondary me-1" data-editar-obra="${o.id}">
                       <i class="bi bi-pencil-square me-1"></i>Editar</button>` : ''}
                   ${podeGerenciar('OBRAS') && o.status === 'ATIVA'
                    ? `<button class="btn btn-sm btn-outline-warning me-1" data-inativar-obra="${o.id}">
                       <i class="bi bi-pause-circle me-1"></i>Inativar</button>` : ''}
                   ${podeGerenciar('OBRAS') && o.status !== 'ATIVA'
                    ? `<button class="btn btn-sm btn-outline-success me-1" data-reativar-obra="${o.id}">
                       <i class="bi bi-play-circle me-1"></i>Reativar</button>` : ''}
                   ${podeGerenciar('OBRAS')
                    ? `<button class="btn btn-sm btn-outline-danger" data-excluir-obra="${o.id}">
                       <i class="bi bi-trash me-1"></i>Excluir</button>` : ''}
                 </td>
               </tr>`).join('')}</tbody>
           </table>`;
    renderPaginacao('#paginacao-obras', 'obras', total);
}

function editarObra(obra) {
    estado.editando.obra = obra.id;
    $('#obra-nome').value = obra.nome;
    $('#obra-endereco').value = obra.endereco || '';
    $('#titulo-form-obra').innerHTML = '<i class="bi bi-pencil-square me-1"></i>Editar obra';
    $('#btn-obra').innerHTML = '<i class="bi bi-check2 me-1"></i>Salvar alterações';
    $('#form-obra').scrollIntoView({ behavior: 'smooth', block: 'center' });
}

function limparFormObra() {
    estado.editando.obra = null;
    $('#obra-nome').value = '';
    $('#obra-endereco').value = '';
    $('#titulo-form-obra').innerHTML = '<i class="bi bi-plus-circle me-1"></i>Nova obra';
    $('#btn-obra').innerHTML = '<i class="bi bi-check2-circle me-1"></i>Cadastrar';
}

$('#form-obra')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    try {
        const editando = estado.editando.obra;
        const corpo = {
            nome: $('#obra-nome').value.trim(),
            endereco: $('#obra-endereco').value.trim() || null
        };
        const obra = await api(editando ? `/obras/${editando}` : '/obras', {
            method: editando ? 'PUT' : 'POST',
            body: JSON.stringify(corpo)
        });
        notificar(editando ? 'Obra atualizada.' : 'Obra cadastrada. Libere o acesso dos usuários a ela.');
        limparFormObra();
        if (!editando) estado.obraId = obra.id;
        estado.todasObras = await api('/obras?tamanho=100');
        estado.obras = estado.todasObras;
        montarSeletorObras();
        if (!editando) await sincronizarObra(false);
        await carregarBase();
        await carregarObras();
    } catch (e) {
        erro(e);
    }
});

async function recarregarObras() {
    estado.todasObras = await api('/obras?tamanho=100');
    estado.obras = estado.todasObras;
    montarSeletorObras();
    await sincronizarObra(false);
    await carregarBase();
    await carregarObras();
}

$('#lista-obras')?.addEventListener('click', async (evento) => {
    const editar = evento.target.closest('[data-editar-obra]');
    const inativar = evento.target.closest('[data-inativar-obra]');
    const reativar = evento.target.closest('[data-reativar-obra]');
    const excluir = evento.target.closest('[data-excluir-obra]');
    try {
        if (editar) {
            const obras = await api('/obras?todos=true&tamanho=100');
            const obra = obras.find((o) => o.id === Number(editar.dataset.editarObra));
            if (obra) editarObra(obra);
        }
        if (inativar) {
            if (!confirm('Inativar esta obra? Ela sai do seletor e das telas operacionais; o histórico é preservado.')) return;
            await api(`/obras/${inativar.dataset.inativarObra}/inativar`, { method: 'PATCH' });
            notificar('Obra inativada.');
            await recarregarObras();
        }
        if (reativar) {
            await api(`/obras/${reativar.dataset.reativarObra}/reativar`, { method: 'PATCH' });
            notificar('Obra reativada.');
            await recarregarObras();
        }
        if (excluir) {
            const id = Number(excluir.dataset.excluirObra);
            if (!confirm('Excluir esta obra? Esta ação não pode ser desfeita.')) return;
            await api(`/obras/${id}`, { method: 'DELETE' });
            notificar('Obra excluída.');
            if (estado.editando.obra === id) limparFormObra();
            await recarregarObras();
        }
    } catch (e) {
        erro(e);
    }
});

$('#btn-pdf-fornecedores')?.addEventListener('click', () => {
    const parametros = new URLSearchParams({ todos: 'true' });
    if (estado.obraId) parametros.set('obraId', String(estado.obraId));
    abrirPdf(`/fornecedores/pdf?${parametros}`).catch(erro);
});

async function carregarFornecedores() {
    const parametros = new URLSearchParams({
        todos: 'true',
        pagina: String(estado.paginas.fornecedores),
        tamanho: '20'
    });
    if (estado.obraId) parametros.set('obraId', String(estado.obraId));
    const { itens, total } = await apiPagina(`/fornecedores?${parametros}`);    const mostrarObra = exibirObra();
    $('#lista-fornecedores').innerHTML = itens.length === 0
        ? '<p class="tabela-vazia mb-0">Nenhum fornecedor para esta obra.</p>'
        : `<table class="table table-sm align-middle">
             <thead><tr><th>ID</th>${mostrarObra ? '<th>Obra</th>' : ''}<th>Nome</th><th>CNPJ/CPF</th><th>Contato</th><th>Telefone</th><th>E-mail</th>${podeVerPix() ? '<th>Tipo PIX</th><th>Chave PIX</th>' : ''}<th>Status</th><th class="text-end">Ações</th></tr></thead>
             <tbody>${itens.map((f) => `
               <tr>
                 <td>${f.id}</td>
                 ${mostrarObra ? `<td>${esc(nomesObras(f.obras))}</td>` : ''}
                 <td>${esc(f.nome)}</td>
                 <td>${esc(documentoComMascara(f.tipoDocumento, f.documento))}</td>
                 <td>${esc(f.contato || '—')}</td>
                 <td>${f.telefone ? esc(mascaraTelefone(f.telefone)) : '—'}</td>
                 <td>${esc(f.email || '—')}</td>
                 ${podeVerPix() ? `<td>${esc(rotuloTipoPix(f.tipoChavePix))}</td><td>${esc(f.chavePix || '—')}</td>` : ''}
                 <td>${f.status}</td>
                 <td class="text-end text-nowrap">
                   ${podeGerenciar('FORNECEDORES') ? `<button class="btn btn-sm btn-outline-secondary me-1" data-editar-fornecedor="${f.id}">
                     <i class="bi bi-pencil-square me-1"></i>Editar</button>` : ''}
                   ${podeGerenciar('FORNECEDORES') && f.status === 'ATIVO'
                    ? `<button class="btn btn-sm btn-outline-warning me-1" data-inativar-fornecedor="${f.id}">
                       <i class="bi bi-pause-circle me-1"></i>Inativar</button>` : ''}
                   ${podeGerenciar('FORNECEDORES') && f.status !== 'ATIVO'
                    ? `<button class="btn btn-sm btn-outline-success me-1" data-reativar-fornecedor="${f.id}">
                       <i class="bi bi-play-circle me-1"></i>Reativar</button>` : ''}
                   ${podeGerenciar('FORNECEDORES')
                    ? `<button class="btn btn-sm btn-outline-danger" data-excluir-fornecedor="${f.id}">
                       <i class="bi bi-trash me-1"></i>Excluir</button>` : ''}
                 </td>
               </tr>`).join('')}</tbody>
           </table>`;
    renderPaginacao('#paginacao-fornecedores', 'fornecedores', total);
}

function editarFornecedor(f) {
    estado.editando.fornecedor = f.id;
    $('#forn-nome').value = f.nome;
    $('#forn-tipo').value = f.tipoDocumento;
    $('#forn-documento').value = mascaraDocumento(f.documento);
    $('#forn-contato').value = f.contato || '';
    $('#forn-telefone').value = mascaraTelefone(f.telefone || '');
    $('#forn-email').value = f.email || '';
    $('#forn-tipo-pix').value = f.tipoChavePix || '';
    $('#forn-pix').value = f.chavePix || '';
    Array.from($('#forn-obra').options).forEach((opcao) => {
        opcao.selected = (f.obras || []).includes(Number(opcao.value));
    });
    $('#titulo-form-fornecedor').innerHTML = '<i class="bi bi-pencil-square me-1"></i>Editar fornecedor';
    $('#btn-fornecedor').innerHTML = '<i class="bi bi-check2 me-1"></i>Salvar alterações';
    $('#form-fornecedor').scrollIntoView({ behavior: 'smooth', block: 'center' });
}

function limparFormFornecedor() {
    estado.editando.fornecedor = null;
    $('#forn-nome').value = '';
    $('#forn-documento').value = '';
    $('#forn-contato').value = '';
    $('#forn-telefone').value = '';
    $('#forn-email').value = '';
    $('#forn-tipo-pix').value = '';
    $('#forn-pix').value = '';
    Array.from($('#forn-obra').options).forEach((opcao) => {
        opcao.selected = estado.obraId !== null && Number(opcao.value) === Number(estado.obraId);
    });
    $('#titulo-form-fornecedor').textContent = 'Novo fornecedor';
    $('#btn-fornecedor').innerHTML = '<i class="bi bi-check2-circle me-1"></i>Cadastrar fornecedor';
}

$('#form-fornecedor')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    try {
        const editando = estado.editando.fornecedor;
        const obras = Array.from($('#forn-obra').selectedOptions)
            .map((opcao) => Number(opcao.value));
        if (obras.length === 0) {
            notificar('Selecione ao menos uma obra para o fornecedor.', 'warning');
            return;
        }
        const corpo = {
            nome: $('#forn-nome').value.trim(),
            tipoDocumento: $('#forn-tipo').value,
            documento: somenteDigitos($('#forn-documento').value),
            contato: $('#forn-contato').value.trim() || null,
            telefone: $('#forn-telefone').value.trim() || null,
            email: $('#forn-email').value.trim() || null,
            tipoChavePix: $('#forn-tipo-pix').value || null,
            chavePix: $('#forn-pix').value.trim() || null,
            obras
        };
        await api(editando ? `/fornecedores/${editando}` : '/fornecedores', {
            method: editando ? 'PUT' : 'POST',
            body: JSON.stringify(corpo)
        });
        notificar(editando ? 'Fornecedor atualizado.' : 'Fornecedor cadastrado.');
        limparFormFornecedor();
        await carregarBase();
        await carregarFornecedores();
    } catch (e) {
        erro(e);
    }
});

$('#lista-fornecedores')?.addEventListener('click', async (evento) => {
    const editar = evento.target.closest('[data-editar-fornecedor]');
    const inativar = evento.target.closest('[data-inativar-fornecedor]');
    const reativar = evento.target.closest('[data-reativar-fornecedor]');
    const excluir = evento.target.closest('[data-excluir-fornecedor]');
    try {
        if (editar) {
            const lista = await api('/fornecedores?todos=true&tamanho=100');
            const fornecedor = lista.find((f) => f.id === Number(editar.dataset.editarFornecedor));
            if (fornecedor) editarFornecedor(fornecedor);
        }
        if (inativar) {
            if (!confirm('Inativar este fornecedor?')) return;
            await api(`/fornecedores/${inativar.dataset.inativarFornecedor}/inativar`, { method: 'PATCH' });
            notificar('Fornecedor inativado.');
            await carregarBase();
            await carregarFornecedores();
        }
        if (reativar) {
            await api(`/fornecedores/${reativar.dataset.reativarFornecedor}/reativar`, { method: 'PATCH' });
            notificar('Fornecedor reativado.');
            await carregarBase();
            await carregarFornecedores();
        }
        if (excluir) {
            const id = Number(excluir.dataset.excluirFornecedor);
            if (!confirm('Excluir este fornecedor? Esta ação não pode ser desfeita.')) return;
            await api(`/fornecedores/${id}`, { method: 'DELETE' });
            notificar('Fornecedor excluído.');
            if (estado.editando.fornecedor === id) limparFormFornecedor();
            await carregarBase();
            await carregarFornecedores();
        }
    } catch (e) {
        erro(e);
    }
});

$('#btn-pdf-funcionarios')?.addEventListener('click', () => {
    const parametros = new URLSearchParams({ ativos: 'false' });
    if (estado.obraId) parametros.set('obraId', String(estado.obraId));
    abrirPdf(`/funcionarios/pdf?${parametros}`).catch(erro);
});

async function carregarFuncionarios() {
    if (!estado.obraId) {
        $('#lista-funcionarios').innerHTML = podeGerenciar('OBRAS')
            ? '<p class="tabela-vazia mb-0">Cadastre uma obra e selecione-a para ver os funcionários.</p>'
            : '<p class="tabela-vazia mb-0">Nenhuma obra liberada para este usuário. Peça ao administrador para liberar uma obra.</p>';
        return;
    }    const { itens, total } = await apiPagina(
        `/obras/${estado.obraId}/funcionarios?ativos=false&pagina=${estado.paginas.funcionarios}&tamanho=20`);
    const mostrarObra = exibirObra();
    $('#lista-funcionarios').innerHTML = itens.length === 0
        ? '<p class="tabela-vazia mb-0">Nenhum funcionário.</p>'
        : `<table class="table table-sm align-middle">
             <thead><tr><th>ID</th>${mostrarObra ? '<th>Obra</th>' : ''}<th>Nome</th><th>CPF</th><th>Função</th><th>Telefone</th><th>Diária</th>${podeVerPix() ? '<th>Tipo PIX</th><th>Chave PIX</th>' : ''}<th>Status</th><th class="text-end">Ações</th></tr></thead>
             <tbody>${itens.map((f) => `
               <tr>
                 <td>${f.id}</td>
                 ${mostrarObra ? `<td>${esc(obraDoRegistro(f))}</td>` : ''}
                 <td>${esc(f.nome)}</td>
                 <td>${esc(mascaraCpf(f.cpf))}</td>
                 <td>${esc(f.funcao || '—')}</td>
                 <td>${f.telefone ? esc(mascaraTelefone(f.telefone)) : '—'}</td>
                 <td>${fmt(f.valorDiaria)}</td>
                 ${podeVerPix() ? `<td>${esc(rotuloTipoPix(f.tipoChavePix))}</td><td>${esc(f.chavePix || '—')}</td>` : ''}
                 <td>${f.status}</td>
                 <td class="text-end text-nowrap">
                   ${podeGerenciar('FUNCIONARIOS') ? `<button class="btn btn-sm btn-outline-secondary me-1" data-editar-funcionario="${f.id}">
                     <i class="bi bi-pencil-square me-1"></i>Editar</button>` : ''}
                   ${podeGerenciar('FUNCIONARIOS') && f.status === 'ATIVO'
                    ? `<button class="btn btn-sm btn-outline-warning me-1" data-inativar-funcionario="${f.id}">
                       <i class="bi bi-pause-circle me-1"></i>Inativar</button>` : ''}
                   ${podeGerenciar('FUNCIONARIOS') && f.status !== 'ATIVO'
                    ? `<button class="btn btn-sm btn-outline-success me-1" data-reativar-funcionario="${f.id}">
                       <i class="bi bi-play-circle me-1"></i>Reativar</button>` : ''}
                   ${podeGerenciar('FUNCIONARIOS')
                    ? `<button class="btn btn-sm btn-outline-danger" data-excluir-funcionario="${f.id}">
                       <i class="bi bi-trash me-1"></i>Excluir</button>` : ''}
                 </td>
               </tr>`).join('')}</tbody>
           </table>`;
    renderPaginacao('#paginacao-funcionarios', 'funcionarios', total);
}

function editarFuncionario(f) {
    estado.editando.funcionario = f.id;
    $('#func-nome').value = f.nome;
    $('#func-cpf').value = mascaraCpf(f.cpf);
    $('#func-funcao').value = f.funcao || '';
    $('#func-telefone').value = f.telefone ? mascaraTelefone(f.telefone) : '';
    $('#func-valor').value = formatarValorInput(f.valorDiaria);
    $('#func-tipo-pix').value = f.tipoChavePix || '';
    $('#func-pix').value = f.chavePix || '';
    $('#titulo-form-funcionario').innerHTML = '<i class="bi bi-pencil-square me-1"></i>Editar funcionário';
    $('#btn-funcionario').innerHTML = '<i class="bi bi-check2 me-1"></i>Salvar alterações';
    $('#form-funcionario').scrollIntoView({ behavior: 'smooth', block: 'center' });
}

function limparFormFuncionario() {
    estado.editando.funcionario = null;
    $('#func-nome').value = '';
    $('#func-cpf').value = '';
    $('#func-funcao').value = '';
    $('#func-telefone').value = '';
    $('#func-valor').value = '';
    $('#func-tipo-pix').value = '';
    $('#func-pix').value = '';
    $('#titulo-form-funcionario').textContent = 'Novo funcionário';
    $('#btn-funcionario').innerHTML = '<i class="bi bi-check2-circle me-1"></i>Cadastrar funcionário';
}

$('#form-funcionario')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    try {
        const editando = estado.editando.funcionario;
        if (!editando && !estado.obraId) {
            notificar('Selecione ou cadastre uma obra antes de cadastrar o funcionário.', 'warning');
            return;
        }
        const corpo = {
            nome: $('#func-nome').value.trim(),
            cpf: somenteDigitos($('#func-cpf').value),
            funcao: $('#func-funcao').value.trim() || null,
            telefone: somenteDigitos($('#func-telefone').value) || null,
            valorDiaria: numeroValor('#func-valor'),
            tipoChavePix: $('#func-tipo-pix').value || null,
            chavePix: $('#func-pix').value.trim() || null
        };
        await api(editando ? `/funcionarios/${editando}` : `/obras/${estado.obraId}/funcionarios`, {
            method: editando ? 'PUT' : 'POST',
            body: JSON.stringify(corpo)
        });
        notificar(editando ? 'Funcionário atualizado.' : 'Funcionário cadastrado.');
        limparFormFuncionario();
        await carregarBase();
        await carregarFuncionarios();
    } catch (e) {
        erro(e);
    }
});

$('#lista-funcionarios')?.addEventListener('click', async (evento) => {
    const editar = evento.target.closest('[data-editar-funcionario]');
    const inativar = evento.target.closest('[data-inativar-funcionario]');
    const reativar = evento.target.closest('[data-reativar-funcionario]');
    const excluir = evento.target.closest('[data-excluir-funcionario]');
    try {
        if (editar) {
            const lista = await api(`/obras/${estado.obraId}/funcionarios?ativos=false&tamanho=100`);
            const funcionario = lista.find((f) => f.id === Number(editar.dataset.editarFuncionario));
            if (funcionario) editarFuncionario(funcionario);
        }
        if (inativar) {
            if (!confirm('Inativar este funcionário?')) return;
            await api(`/funcionarios/${inativar.dataset.inativarFuncionario}/inativar`, { method: 'PATCH' });
            notificar('Funcionário inativado.');
            await carregarBase();
            await carregarFuncionarios();
        }
        if (reativar) {
            await api(`/funcionarios/${reativar.dataset.reativarFuncionario}/reativar`, { method: 'PATCH' });
            notificar('Funcionário reativado.');
            await carregarBase();
            await carregarFuncionarios();
        }
        if (excluir) {
            const id = Number(excluir.dataset.excluirFuncionario);
            if (!confirm('Excluir este funcionário? Esta ação não pode ser desfeita.')) return;
            await api(`/funcionarios/${id}`, { method: 'DELETE' });
            notificar('Funcionário excluído.');
            if (estado.editando.funcionario === id) limparFormFuncionario();
            await carregarBase();
            await carregarFuncionarios();
        }
    } catch (e) {
        erro(e);
    }
});

/* -------------------------------------------------------------- usuários -- */

function nomesObras(ids) {
    return (ids || []).map((id) => estado.todasObras.find((o) => o.id === id)?.nome)
        .filter(Boolean).join(', ') || '—';
}

function renderPermissoes(container, marcadas = []) {
    const alvo = typeof container === 'string' ? $(container) : container;
    if (!alvo) return;
    alvo.innerHTML = PERMISSOES.map(([chave, rotulo]) => `
        <div class="col-md-4">
            <div class="form-check">
                <input class="form-check-input" type="checkbox" name="permissao"
                       id="perm-${alvo.id}-${chave}" value="${chave}"
                       ${marcadas.includes(chave) ? 'checked' : ''}>
                <label class="form-check-label small" for="perm-${alvo.id}-${chave}">
                    ${esc(rotulo)}
                </label>
            </div>
        </div>`).join('');
}

function permissoesSelecionadas(container) {
    return $$(`${container} input[name="permissao"]:checked`).map((input) => input.value);
}

function aplicarModoAdmin(adminId, permissoesId) {
    const admin = !!$(adminId)?.checked;
    $$(`${permissoesId} input[name="permissao"]`).forEach((input) => {
        input.disabled = admin;
        if (admin) input.checked = true;
    });
}

$('#btn-pdf-usuarios')?.addEventListener('click', () => {
    const parametros = new URLSearchParams();
    if (estado.obraId) parametros.set('obraId', String(estado.obraId));
    abrirPdf(`/usuarios/pdf?${parametros}`).catch(erro);
});

async function carregarUsuarios() {
    if ($('#user-permissoes') && !$('#user-permissoes').children.length) {
        renderPermissoes('#user-permissoes');
    }
    const parametros = new URLSearchParams({
        pagina: String(estado.paginas.usuarios),
        tamanho: '20'
    });
    if (estado.obraId) parametros.set('obraId', String(estado.obraId));
    const { itens, total } = await apiPagina(`/usuarios?${parametros}`);
    estado.usuarios = itens;
    $('#lista-usuarios').innerHTML = itens.length === 0
        ? '<p class="tabela-vazia mb-0">Nenhum usuário.</p>'
        : `<table class="table table-sm align-middle">
             <thead><tr><th>ID</th><th>Nome</th><th>E-mail</th><th>Acesso / permissões</th><th>Obras</th><th>Status</th><th class="text-end">Ações</th></tr></thead>
             <tbody>${itens.map((u) => `
               <tr>
                 <td>${u.id}</td>
                 <td>${esc(u.nome)}</td>
                 <td>${esc(u.email)}</td>
                 <td>${u.perfil === 'ADMIN'
                    ? '<span class="badge text-bg-dark">Administrador</span>'
                    : (u.permissoes && u.permissoes.length
                        ? u.permissoes.map((p) => `<span class="badge text-bg-light border me-1">${esc(rotuloPermissao(p))}</span>`).join('')
                        : '<span class="text-muted small">Sem acesso</span>')}</td>
                 <td>${esc(nomesObras(u.obras))}</td>
                 <td>${u.status}${u.deveTrocarSenha ? ' <span class="badge text-bg-warning">troca de senha</span>' : ''}</td>
                 <td class="text-end text-nowrap">
                   <button class="btn btn-sm btn-outline-secondary" data-editar-usuario="${u.id}">
                     <i class="bi bi-pencil-square me-1"></i>Editar</button>
                   <button class="btn btn-sm btn-outline-primary" data-redefinir-senha="${u.id}">
                     <i class="bi bi-key me-1"></i>Redefinir senha</button>
                   ${u.status === 'ATIVO'
                    ? `<button class="btn btn-sm btn-outline-danger" data-desativar-usuario="${u.id}">
                         <i class="bi bi-person-dash me-1"></i>Desativar</button>`
                    : `<button class="btn btn-sm btn-outline-success" data-reativar-usuario="${u.id}">
                         <i class="bi bi-person-check me-1"></i>Reativar</button>`}
                   ${u.id === estado.usuario.usuarioId
                    ? ''
                    : `<button class="btn btn-sm btn-outline-danger" data-excluir-usuario="${u.id}">
                         <i class="bi bi-trash me-1"></i>Excluir</button>`}
                 </td>
               </tr>`).join('')}</tbody>
           </table>`;
    renderPaginacao('#paginacao-usuarios', 'usuarios', total);
}

$('#user-admin')?.addEventListener('change', () => {
    aplicarModoAdmin('#user-admin', '#user-permissoes');
});

$('#edit-user-admin')?.addEventListener('change', () => {
    aplicarModoAdmin('#edit-user-admin', '#edit-user-permissoes');
});

$('#form-usuario')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    try {
        const admin = $('#user-admin').checked;
        const permissoes = admin ? [] : permissoesSelecionadas('#user-permissoes');
        if (!admin && permissoes.length === 0
                && !confirm('Este usuário ficará sem nenhuma tela liberada. Continuar?')) {
            return;
        }
        const obras = Array.from($('#user-obra').selectedOptions).map((o) => Number(o.value));
        const senha = await api('/usuarios', {
            method: 'POST',
            body: JSON.stringify({
                nome: $('#user-nome').value.trim(),
                email: $('#user-email').value.trim(),
                perfil: admin ? 'ADMIN' : 'USUARIO',
                obras,
                permissoes
            })
        });
        const aviso = $('#senha-temporaria');
        aviso.textContent = `Usuário criado. Senha temporária: ${senha} (troca obrigatória no primeiro acesso).`;
        aviso.classList.remove('d-none');
        $('#user-nome').value = '';
        $('#user-email').value = '';
        $('#user-admin').checked = false;
        renderPermissoes('#user-permissoes');
        notificar('Usuário criado.');
        await carregarUsuarios();
    } catch (e) {
        erro(e);
    }
});

function abrirEditarUsuario(usuario) {
    $('#edit-user-id').value = usuario.id;
    $('#edit-user-nome').value = usuario.nome;
    $('#edit-user-email').value = usuario.email;
    const admin = usuario.perfil === 'ADMIN';
    $('#edit-user-admin').checked = admin;
    renderPermissoes('#edit-user-permissoes', admin ? [] : (usuario.permissoes || []));
    aplicarModoAdmin('#edit-user-admin', '#edit-user-permissoes');
    Array.from($('#edit-user-obra').options).forEach((opcao) => {
        opcao.selected = (usuario.obras || []).includes(Number(opcao.value));
    });
    $('#edit-user-erro').classList.add('d-none');
    bootstrap.Modal.getOrCreateInstance($('#modal-usuario')).show();
}

$('#form-editar-usuario')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    const caixa = $('#edit-user-erro');
    caixa.classList.add('d-none');
    try {
        const id = Number($('#edit-user-id').value);
        const admin = $('#edit-user-admin').checked;
        const permissoes = admin ? [] : permissoesSelecionadas('#edit-user-permissoes');
        if (!admin && permissoes.length === 0
                && !confirm('Este usuário ficará sem nenhuma tela liberada. Continuar?')) {
            return;
        }
        const obras = Array.from($('#edit-user-obra').selectedOptions).map((o) => Number(o.value));
        await api(`/usuarios/${id}`, {
            method: 'PUT',
            body: JSON.stringify({
                nome: $('#edit-user-nome').value.trim(),
                email: $('#edit-user-email').value.trim(),
                perfil: admin ? 'ADMIN' : 'USUARIO',
                obras,
                permissoes
            })
        });
        bootstrap.Modal.getOrCreateInstance($('#modal-usuario')).hide();
        notificar('Usuário atualizado.');
        await carregarUsuarios();
    } catch (e) {
        caixa.textContent = e.message;
        caixa.classList.remove('d-none');
        if (e.campos) {
            Object.keys(e.campos).forEach((campo) => {
                const entrada = $(`#edit-user-${campo}`);
                if (entrada) entrada.classList.add('campo-invalido');
            });
        }
    }
});

$('#lista-usuarios')?.addEventListener('click', async (evento) => {
    const editar = evento.target.closest('[data-editar-usuario]');
    const redefinir = evento.target.closest('[data-redefinir-senha]');
    const desativar = evento.target.closest('[data-desativar-usuario]');
    const reativar = evento.target.closest('[data-reativar-usuario]');
    const excluirUsuario = evento.target.closest('[data-excluir-usuario]');
    try {
        if (editar) {
            const usuario = estado.usuarios.find((u) => u.id === Number(editar.dataset.editarUsuario));
            if (usuario) abrirEditarUsuario(usuario);
        }
        if (redefinir) {
            if (!confirm('Redefinir a senha deste usuário? Uma senha temporária será exibida.')) return;
            const senha = await api(`/usuarios/${redefinir.dataset.redefinirSenha}/redefinir-senha`, { method: 'POST' });
            const aviso = $('#senha-temporaria');
            aviso.textContent = `Senha temporária: ${senha} (o usuário deverá trocá-la no próximo acesso).`;
            aviso.classList.remove('d-none');
            notificar('Senha redefinida.');
            await carregarUsuarios();
        }
        if (desativar) {
            if (!confirm('Desativar este usuário?')) return;
            await api(`/usuarios/${desativar.dataset.desativarUsuario}/desativar`, { method: 'PATCH' });
            notificar('Usuário desativado.');
            await carregarUsuarios();
        }
        if (reativar) {
            await api(`/usuarios/${reativar.dataset.reativarUsuario}/reativar`, { method: 'PATCH' });
            notificar('Usuário reativado.');
            await carregarUsuarios();
        }
        if (excluirUsuario) {
            if (!confirm('Excluir este usuário? Esta ação não pode ser desfeita.')) return;
            await api(`/usuarios/${excluirUsuario.dataset.excluirUsuario}`, { method: 'DELETE' });
            notificar('Usuário excluído.');
            await carregarUsuarios();
        }
    } catch (e) {
        erro(e);
    }
});

/* --------------------------------------------------------- configurações -- */

const carimbo = () => {
    const agora = new Date();
    const dois = (numero) => String(numero).padStart(2, '0');
    return `${agora.getFullYear()}${dois(agora.getMonth() + 1)}${dois(agora.getDate())}`
        + `-${dois(agora.getHours())}${dois(agora.getMinutes())}${dois(agora.getSeconds())}`;
};

const totalRegistros = (registros) => Object.values(registros || {})
    .reduce((soma, valor) => soma + Number(valor || 0), 0);

async function carregarConfiguracoes() {
    // As ações da página geram o download diretamente; nada a carregar ao abrir.
}

$('#btn-config-backup')?.addEventListener('click', () => {
    baixarArquivo('/configuracao/exportar', `sgo-backup-${carimbo()}.zip`,
        'Backup baixado.');
});

$('#btn-exportar-zip')?.addEventListener('click', () => {
    baixarArquivo('/configuracao/exportar', `sgo-backup-${carimbo()}.zip`,
        'Exportação completa gerada.');
});

$('#btn-exportar-json')?.addEventListener('click', () => {
    baixarArquivo('/configuracao/exportar.json', `sgo-dados-${carimbo()}.json`,
        'Exportação dos dados gerada.');
});

$('#form-importar')?.addEventListener('submit', async (evento) => {
    evento.preventDefault();
    const entrada = $('#importar-arquivo');
    if (!entrada.files.length) {
        notificar('Selecione o arquivo de backup.', 'warning');
        return;
    }
    const arquivo = entrada.files[0];
    const confirmado = confirm(`Importar "${arquivo.name}"?\n\n`
        + 'TODOS os dados atuais serão apagados e substituídos pelo conteúdo do arquivo.\n'
        + 'Todos os usuários serão desconectados. Esta ação não pode ser desfeita.');
    if (!confirmado) return;

    const dados = new FormData();
    dados.append('arquivo', arquivo);
    const botao = $('#btn-importar');
    botao.disabled = true;
    try {
        const resultado = await api('/configuracao/importar', { method: 'POST', body: dados });
        alert(`Importação concluída.\n\n${totalRegistros(resultado.registros)} registros e `
            + `${resultado.arquivos} arquivos restaurados.\nEntre novamente com o usuário restaurado.`);
        window.location.href = 'index.html';
    } catch (e) {
        erro(e);
        botao.disabled = false;
    }
});

/* ---------------------------------------------------------------- início - */

(async function boot() {
    const naLogin = !!$('#form-login');
    try {
        estado.usuario = await api('/auth/eu');
        if (naLogin) {
            window.location.href = paginaInicial(estado.usuario);
            return;
        }
        await iniciar();
    } catch {
        estado.usuario = null;
        if (!naLogin) {
            window.location.href = 'index.html';
        }
    }
})();
