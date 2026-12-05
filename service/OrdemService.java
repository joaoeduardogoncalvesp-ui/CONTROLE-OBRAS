package br.ueg.sgo.service;

import br.ueg.sgo.service.AuditoriaService;
import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Fornecedor;
import br.ueg.sgo.repository.FornecedorRepository;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.repository.ObraRepository;
import br.ueg.sgo.model.OrdemCompra;
import br.ueg.sgo.model.StatusOrdem;
import br.ueg.sgo.repository.OrdemRepository;
import br.ueg.sgo.model.Pagamento;
import br.ueg.sgo.model.OrigemPagamento;
import br.ueg.sgo.model.StatusPagamento;
import br.ueg.sgo.model.TipoPagamento;
import br.ueg.sgo.repository.PagamentoRepository;
import br.ueg.sgo.model.LocacaoFerramenta;
import br.ueg.sgo.model.PedidoOrcamento;
import br.ueg.sgo.model.StatusLocacao;
import br.ueg.sgo.model.StatusPedido;
import br.ueg.sgo.repository.LocacaoFerramentaRepository;
import br.ueg.sgo.repository.PedidoRepository;
import br.ueg.sgo.service.SequenciaService;
import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.exception.RegraNegocioException;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.service.AcessoService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.annotation.Lazy;

import java.math.BigDecimal;
import java.util.List;

@Service
public class OrdemService {

    private static final int DESCRICAO_MAX = 200;
    private static final int ASSUNTO_MAX = 160;

    private final PedidoRepository pedidos;
    private final OrdemRepository ordens;
    private final FornecedorRepository fornecedores;
    private final ObraRepository obras;
    private final LocacaoFerramentaRepository locacoes;
    private final PagamentoRepository pagamentos;
    private final SequenciaService sequencia;
    private final AcessoService acesso;
    private final AuditoriaService auditoria;
    private final PagamentoService pagamentoService;

    public OrdemService(PedidoRepository pedidos,
                        OrdemRepository ordens,
                        FornecedorRepository fornecedores,
                        ObraRepository obras,
                        LocacaoFerramentaRepository locacoes,
                        PagamentoRepository pagamentos,
                        SequenciaService sequencia,
                        AcessoService acesso,
                        AuditoriaService auditoria,
                        @Lazy PagamentoService pagamentoService) {
        this.pedidos = pedidos;
        this.ordens = ordens;
        this.fornecedores = fornecedores;
        this.obras = obras;
        this.locacoes = locacoes;
        this.pagamentos = pagamentos;
        this.sequencia = sequencia;
        this.acesso = acesso;
        this.auditoria = auditoria;
        this.pagamentoService = pagamentoService;
    }

    @Transactional
    public OrdemCompra criarOrdem(Sessao sessao, Long obraId, Long pedidoId, Long fornecedorId,
                                  BigDecimal valorTotal, String anexoCaminho, String anexoTipo) {
        return criarOrdem(sessao, obraId, pedidoId, fornecedorId, valorTotal,
                anexoCaminho, anexoTipo, null);
    }

    @Transactional
    public OrdemCompra criarOrdem(Sessao sessao, Long obraId, Long pedidoId, Long fornecedorId,
                                  BigDecimal valorTotal, String anexoCaminho, String anexoTipo,
                                  Long anexoTamanho) {
        return criarOrdem(sessao, obraId, pedidoId, fornecedorId, valorTotal,
                anexoCaminho, anexoTipo, anexoTamanho, null);
    }

    @Transactional
    public OrdemCompra criarOrdem(Sessao sessao, Long obraId, Long pedidoId, Long fornecedorId,
                                  BigDecimal valorTotal, String anexoCaminho, String anexoTipo,
                                  Long anexoTamanho, String descricao) {
        return criarOrdem(sessao, obraId, pedidoId, fornecedorId, valorTotal,
                anexoCaminho, anexoTipo, anexoTamanho, descricao, null);
    }

    @Transactional
    public OrdemCompra criarOrdem(Sessao sessao, Long obraId, Long pedidoId, Long fornecedorId,
                                  BigDecimal valorTotal, String anexoCaminho, String anexoTipo,
                                  Long anexoTamanho, String descricao, String assunto) {
        acesso.exigirAcao(sessao, Permissao.COMPRAS, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN, Perfil.ALMOXARIFADO);
        acesso.exigirObra(sessao, obraId);

        if (valorTotal == null || valorTotal.signum() <= 0) {
            throw new RegraNegocioException("valor total deve ser maior que zero");
        }
        String descricaoLimpa = normalizarDescricao(descricao);
        String assuntoLimpo = normalizarAssunto(assunto);

        Obra obra = obras.findById(obraId)
                .orElseThrow(() -> new NaoEncontradoException("obra não encontrada"));

        OrdemCompra ordem = new OrdemCompra();
        ordem.setObra(obra);
        ordem.setValorTotal(valorTotal);
        ordem.setStatus(StatusOrdem.CRIADA);
        ordem.setCriadoPor(sessao.usuarioId());
        ordem.setAnexoCaminho(anexoCaminho);
        ordem.setAnexoTipo(anexoTipo);
        ordem.setAnexoTamanho(anexoTamanho);

        if (pedidoId != null) {
            PedidoOrcamento pedido = pedidos.findById(pedidoId)
                    .orElseThrow(() -> new NaoEncontradoException("pedido não encontrado"));
            acesso.exigirObra(sessao, pedido.getObra().getId());
            if (!pedido.getObra().getId().equals(obraId)) {
                throw new RegraNegocioException("o pedido pertence a outra obra");
            }
            if (pedido.getStatus() != StatusPedido.ENVIADO) {
                throw new RegraNegocioException("pedido já virou ordem");
            }
            if (pedido.getFornecedor() == null) {
                throw new RegraNegocioException("pedido sem fornecedor cadastrado não gera ordem");
            }
            ordem.setFornecedor(pedido.getFornecedor());
            ordem.setPedido(pedido);
            pedido.setStatus(StatusPedido.VIROU_ORDEM);
            pedidos.save(pedido);
            if (descricaoLimpa == null) {
                descricaoLimpa = descricaoItens(pedido);
            }
            if (assuntoLimpo == null) {
                assuntoLimpo = assuntoPedido(pedido);
            }
        } else {
            Fornecedor fornecedor = fornecedores.findById(fornecedorId)
                    .orElseThrow(() -> new NaoEncontradoException("fornecedor não encontrado"));
            if (!fornecedor.isAtivo()) {
                throw new RegraNegocioException("fornecedor inativo não aparece em novas seleções");
            }
            ordem.setFornecedor(fornecedor);
        }

        ordem.setDescricao(descricaoLimpa);
        ordem.setAssunto(assuntoLimpo);
        ordem.setNumero(sequencia.proximoNumero("N", ".%03d"));
        OrdemCompra salva = ordens.save(ordem);
        auditoria.registrar("ORDEM", salva.getId(), "criado",
                null, StatusOrdem.CRIADA, sessao.usuarioId());
        if (pedidoId != null) {
            auditoria.registrar("PEDIDO", pedidoId, "status",
                    StatusPedido.ENVIADO, StatusPedido.VIROU_ORDEM, sessao.usuarioId());
        }
        return salva;
    }

    @Transactional
    public OrdemCompra criarOrdemLocacao(Sessao sessao, LocacaoFerramenta locacao) {
        acesso.exigirAcao(sessao, Permissao.COMPRAS, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN, Perfil.ALMOXARIFADO);
        acesso.exigirObra(sessao, locacao.getObra().getId());

        if (locacao.getStatus() != StatusLocacao.PENDENTE) {
            throw new RegraNegocioException("somente locação pendente pode ser enviada para pagamento");
        }
        if (locacao.getValor() == null || locacao.getValor().signum() <= 0) {
            throw new RegraNegocioException("valor da locação deve ser maior que zero");
        }
        if (ordens.existsByLocacao_IdAndStatusNot(locacao.getId(), StatusOrdem.CANCELADA)) {
            throw new RegraNegocioException("locação já possui solicitação de pagamento");
        }

        OrdemCompra ordem = new OrdemCompra();
        ordem.setObra(locacao.getObra());
        ordem.setFornecedor(locacao.getFornecedor());
        ordem.setLocacao(locacao);
        ordem.setAssunto(limitar("Locação - " + locacao.getDescricao(), ASSUNTO_MAX));
        String descricaoLocacao = "Locação - " + locacao.getDescricao();
        ordem.setDescricao(descricaoLocacao.length() > DESCRICAO_MAX
                ? descricaoLocacao.substring(0, DESCRICAO_MAX) : descricaoLocacao);
        ordem.setValorTotal(locacao.getValor());
        ordem.setStatus(StatusOrdem.CRIADA);
        ordem.setCriadoPor(sessao.usuarioId());
        ordem.setNumero(sequencia.proximoNumero("N", ".%03d"));
        OrdemCompra salva = ordens.save(ordem);
        auditoria.registrar("ORDEM", salva.getId(), "criado",
                null, StatusOrdem.CRIADA, sessao.usuarioId());
        return salva;
    }

    @Transactional
    public Pagamento aprovar(Sessao sessao, Long ordemId) {
        // Locação gerada para pagamento pode ser aprovada pelo setor de locações,
        // já que a solicitação nasce da tela de locações e não de Compras.
        acesso.exigirAcao(sessao, Permissao.LOCACOES, Perfil.GESTOR, Perfil.FINANCEIRO,
                Perfil.ADMIN, Perfil.ALMOXARIFADO);

        OrdemCompra ordem = ordens.findById(ordemId)
                .orElseThrow(() -> new NaoEncontradoException("ordem não encontrada"));
        acesso.exigirObra(sessao, ordem.getObra().getId());

        if (ordem.getStatus() != StatusOrdem.CRIADA) {
            throw new RegraNegocioException("somente ordem CRIADA pode ser aprovada");
        }

        ordem.setStatus(StatusOrdem.APROVADA);
        ordens.save(ordem);

        Pagamento pagamento = new Pagamento();
        pagamento.setObra(ordem.getObra());
        pagamento.setTipo(TipoPagamento.ORDEM_COMPRA);
        pagamento.setFavorecidoNome(ordem.getFornecedor().getNome());
        pagamento.setChavePix(ordem.getFornecedor().getChavePix());
        pagamento.setValor(ordem.getValorTotal());
        pagamento.setStatus(StatusPagamento.PENDENTE);
        pagamento.setOrigemTipo(OrigemPagamento.ORDEM_COMPRA.name());
        pagamento.setOrigemId(ordem.getId());
        pagamentos.save(pagamento);

        auditoria.registrar("ORDEM", ordemId, "status", StatusOrdem.CRIADA, StatusOrdem.APROVADA, sessao.usuarioId());
        auditoria.registrar("PAGAMENTO", pagamento.getId(), "criado",
                null, StatusPagamento.PENDENTE, sessao.usuarioId());
        return pagamento;
    }

    /**
     * Cancela uma solicitação de pagamento. Quando já está paga, o pagamento é
     * estornado: o gasto gerado é removido, a solicitação volta para APROVADA
     * com o pagamento PENDENTE e o pedido de origem volta para VIROU_ORDEM
     * (deixando de estar faturado).
     */
    @Transactional
    public void cancelar(Sessao sessao, Long ordemId) {
        acesso.exigirAcao(sessao, Permissao.COMPRAS, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        OrdemCompra ordem = ordens.findById(ordemId)
                .orElseThrow(() -> new NaoEncontradoException("ordem não encontrada"));
        acesso.exigirObra(sessao, ordem.getObra().getId());

        if (ordem.getStatus() == StatusOrdem.PAGA) {
            Pagamento pagamento = pagamentos
                    .findByOrigemTipoAndOrigemId("ORDEM_COMPRA", ordemId)
                    .orElseThrow(() -> new RegraNegocioException(
                            "pagamento da solicitação não encontrado"));
            pagamentoService.estornar(sessao, pagamento.getId());
            return;
        }
        if (ordem.getStatus() == StatusOrdem.CANCELADA) {
            throw new RegraNegocioException("ordem já cancelada");
        }

        if (ordem.getStatus() == StatusOrdem.APROVADA) {
            pagamentos.findByOrigemTipoAndOrigemId("ORDEM_COMPRA", ordemId).ifPresent(pagamento -> {
                if (pagamento.getStatus() != StatusPagamento.PENDENTE) {
                    throw new RegraNegocioException("ordem já paga não pode ser cancelada");
                }
                pagamentos.delete(pagamento);
                pagamentos.flush();
                auditoria.registrar("PAGAMENTO", pagamento.getId(), "status",
                        StatusPagamento.PENDENTE, "REMOVIDO", sessao.usuarioId());
            });
        }

        StatusOrdem anterior = ordem.getStatus();
        ordem.setStatus(StatusOrdem.CANCELADA);
        ordens.save(ordem);
        devolverLocacaoParaPendente(ordem, sessao);
        auditoria.registrar("ORDEM", ordemId, "status", anterior, StatusOrdem.CANCELADA, sessao.usuarioId());
    }

    /**
     * Reativa uma solicitação de pagamento cancelada, devolvendo-a para CRIADA
     * e, quando veio de um pedido de orçamento, devolve o pedido para ENVIADO.
     */
    @Transactional
    public OrdemCompra reativar(Sessao sessao, Long ordemId) {
        acesso.exigirAcao(sessao, Permissao.COMPRAS, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        OrdemCompra ordem = ordens.findById(ordemId)
                .orElseThrow(() -> new NaoEncontradoException("ordem não encontrada"));
        acesso.exigirObra(sessao, ordem.getObra().getId());

        StatusOrdem anterior = ordem.getStatus();
        if (anterior == StatusOrdem.CRIADA) {
            return ordem;
        }
        if (anterior != StatusOrdem.CANCELADA) {
            throw new RegraNegocioException("somente solicitação cancelada pode ser reativada");
        }

        ordem.setStatus(StatusOrdem.CRIADA);
        OrdemCompra salva = ordens.save(ordem);
        auditoria.registrar("ORDEM", ordemId, "status",
                anterior, StatusOrdem.CRIADA, sessao.usuarioId());

        PedidoOrcamento pedido = ordem.getPedido();
        if (pedido != null && pedido.getStatus() != StatusPedido.PEDIDO_FATURADO) {
            StatusPedido statusAnterior = pedido.getStatus();
            pedido.setStatus(StatusPedido.VIROU_ORDEM);
            pedidos.save(pedido);
            if (statusAnterior != StatusPedido.VIROU_ORDEM) {
                auditoria.registrar("PEDIDO", pedido.getId(), "status",
                        statusAnterior, StatusPedido.VIROU_ORDEM, sessao.usuarioId());
            }
        }
        return salva;
    }

    @Transactional
    public OrdemCompra atualizar(Sessao sessao, Long ordemId, Long fornecedorId, BigDecimal valorTotal) {
        return atualizar(sessao, ordemId, fornecedorId, valorTotal, null);
    }

    @Transactional
    public OrdemCompra atualizar(Sessao sessao, Long ordemId, Long fornecedorId,
                                 BigDecimal valorTotal, String descricao) {
        return atualizar(sessao, ordemId, fornecedorId, valorTotal, descricao, null);
    }

    @Transactional
    public OrdemCompra atualizar(Sessao sessao, Long ordemId, Long fornecedorId,
                                 BigDecimal valorTotal, String descricao, String assunto) {
        acesso.exigirAcao(sessao, Permissao.COMPRAS, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN, Perfil.ALMOXARIFADO);

        OrdemCompra ordem = ordens.findById(ordemId)
                .orElseThrow(() -> new NaoEncontradoException("ordem não encontrada"));
        acesso.exigirObra(sessao, ordem.getObra().getId());

        if (ordem.getStatus() != StatusOrdem.CRIADA) {
            throw new RegraNegocioException("somente solicitação CRIADA pode ser editada");
        }
        if (ordem.getLocacao() != null) {
            throw new RegraNegocioException(
                    "solicitação gerada por locação não pode ser editada");
        }
        if (valorTotal == null || valorTotal.signum() <= 0) {
            throw new RegraNegocioException("valor total deve ser maior que zero");
        }

        Fornecedor fornecedor = fornecedores.findById(fornecedorId)
                .orElseThrow(() -> new NaoEncontradoException("fornecedor não encontrado"));
        if (!fornecedor.isAtivo()) {
            throw new RegraNegocioException("fornecedor inativo não aparece em novas seleções");
        }

        ordem.setFornecedor(fornecedor);
        ordem.setValorTotal(valorTotal);
        ordem.setDescricao(normalizarDescricao(descricao));
        ordem.setAssunto(normalizarAssunto(assunto));
        auditoria.registrar("ORDEM", ordemId, "alterado", null, ordem.getNumero(), sessao.usuarioId());
        return ordens.save(ordem);
    }

    private String normalizarAssunto(String assunto) {
        if (assunto == null || assunto.isBlank()) {
            return null;
        }
        String limpa = assunto.trim();
        if (limpa.length() > ASSUNTO_MAX) {
            throw new RegraNegocioException(
                    "assunto deve ter no máximo " + ASSUNTO_MAX + " caracteres");
        }
        return limpa;
    }

    private String assuntoPedido(PedidoOrcamento pedido) {
        String assunto = "Pedido " + pedido.getNumero();
        String primeiro = pedido.getItens().isEmpty()
                ? null : pedido.getItens().getFirst().getDescricao();
        if (primeiro != null && !primeiro.isBlank()) {
            assunto = assunto + " - " + primeiro;
        }
        return limitar(assunto, ASSUNTO_MAX);
    }

    private String limitar(String valor, int maximo) {
        return valor.length() > maximo ? valor.substring(0, maximo) : valor;
    }

    private String normalizarDescricao(String descricao) {
        if (descricao == null || descricao.isBlank()) {
            return null;
        }
        String limpa = descricao.trim();
        if (limpa.length() > DESCRICAO_MAX) {
            throw new RegraNegocioException(
                    "descrição deve ter no máximo " + DESCRICAO_MAX + " caracteres");
        }
        return limpa;
    }

    private String descricaoItens(PedidoOrcamento pedido) {
        String descricao = pedido.getItens().stream()
                .map(br.ueg.sgo.model.PedidoItem::getDescricao)
                .collect(java.util.stream.Collectors.joining("; "));
        return limitar(descricao, DESCRICAO_MAX);
    }

    @Transactional
    public void excluir(Sessao sessao, Long ordemId) {
        acesso.exigirAcao(sessao, Permissao.COMPRAS, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN);

        OrdemCompra ordem = ordens.findById(ordemId)
                .orElseThrow(() -> new NaoEncontradoException("ordem não encontrada"));
        acesso.exigirObra(sessao, ordem.getObra().getId());

        if (ordem.getStatus() == StatusOrdem.PAGA) {
            throw new RegraNegocioException("solicitação já paga não pode ser excluída");
        }

        pagamentos.findByOrigemTipoAndOrigemId("ORDEM_COMPRA", ordemId).ifPresent(pagamento -> {
            if (pagamento.getStatus() != StatusPagamento.PENDENTE) {
                throw new RegraNegocioException("solicitação já paga não pode ser excluída");
            }
            pagamentos.delete(pagamento);
            pagamentos.flush();
            auditoria.registrar("PAGAMENTO", pagamento.getId(), "status",
                    StatusPagamento.PENDENTE, "REMOVIDO", sessao.usuarioId());
        });

        if (ordem.getPedido() != null) {
            PedidoOrcamento pedido = ordem.getPedido();
            StatusPedido anterior = pedido.getStatus();
            pedido.setStatus(StatusPedido.ENVIADO);
            pedidos.save(pedido);
            auditoria.registrar("PEDIDO", pedido.getId(), "status",
                    anterior, StatusPedido.ENVIADO, sessao.usuarioId());
        }

        devolverLocacaoParaPendente(ordem, sessao);
        auditoria.registrar("ORDEM", ordemId, "exclusao", ordem.getNumero(), null, sessao.usuarioId());
        ordens.delete(ordem);
        ordens.flush();
    }

    private void devolverLocacaoParaPendente(OrdemCompra ordem, Sessao sessao) {
        if (ordem.getLocacao() == null) {
            return;
        }
        LocacaoFerramenta locacao = ordem.getLocacao();
        if (locacao.getStatus() == StatusLocacao.ENVIADA_PAGAMENTO) {
            locacao.setStatus(StatusLocacao.PENDENTE);
            locacoes.save(locacao);
            auditoria.registrar("LOCACAO_FERRAMENTA", locacao.getId(), "status",
                    StatusLocacao.ENVIADA_PAGAMENTO, StatusLocacao.PENDENTE, sessao.usuarioId());
        }
        ordem.setLocacao(null);
        ordens.save(ordem);
    }

    @Transactional
    public OrdemCompra trocarAnexo(Sessao sessao, Long ordemId, String caminho, String tipo) {
        return trocarAnexo(sessao, ordemId, caminho, tipo, null);
    }

    @Transactional
    public OrdemCompra trocarAnexo(Sessao sessao, Long ordemId, String caminho,
                                   String tipo, Long tamanho) {
        acesso.exigirAcao(sessao, Permissao.COMPRAS, Perfil.GESTOR, Perfil.FINANCEIRO, Perfil.ADMIN, Perfil.ALMOXARIFADO);
        OrdemCompra ordem = ordens.findById(ordemId)
                .orElseThrow(() -> new NaoEncontradoException("ordem não encontrada"));
        acesso.exigirObra(sessao, ordem.getObra().getId());
        if (ordem.getStatus() == StatusOrdem.PAGA) {
            throw new RegraNegocioException("ordem paga não permite troca de anexo");
        }
        String anterior = ordem.getAnexoCaminho();
        ordem.setAnexoCaminho(caminho);
        ordem.setAnexoTipo(tipo);
        ordem.setAnexoTamanho(tamanho);
        OrdemCompra salva = ordens.save(ordem);
        auditoria.registrar("ORDEM", ordemId, "anexo", anterior, caminho, sessao.usuarioId());
        return salva;
    }

    @Transactional
    public OrdemCompra removerAnexo(Sessao sessao, Long ordemId) {
        return trocarAnexo(sessao, ordemId, null, null);
    }

    @Transactional(readOnly = true)
    public OrdemCompra buscarOrdem(Sessao sessao, Long ordemId) {
        OrdemCompra ordem = ordens.findById(ordemId)
                .orElseThrow(() -> new NaoEncontradoException("ordem não encontrada"));
        acesso.exigirObra(sessao, ordem.getObra().getId());
        return ordem;
    }

    @Transactional(readOnly = true)
    public List<OrdemCompra> listarOrdens(Sessao sessao, Long obraId) {
        if (obraId != null) {
            acesso.exigirObra(sessao, obraId);
        }
        return ordens.findAll().stream()
                .filter(o -> (obraId == null || o.getObra().getId().equals(obraId)))
                .filter(o -> sessao.temObra(o.getObra().getId()))
                .sorted((a, b) -> Long.compare(b.getId(), a.getId()))
                .toList();
    }

    @Transactional(readOnly = true)
    public String textoOrdem(OrdemCompra ordem) {
        return "Olá! Segue solicitação de pagamento " + ordem.getNumero()
                + ", no valor de R$ " + ordem.getValorTotal().setScale(2).toPlainString()
                + ". Obrigado!";
    }
}
