package br.ueg.sgo.service;

import br.ueg.sgo.service.AuditoriaService;
import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.exception.RegraNegocioException;
import br.ueg.sgo.service.AcessoService;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Diaria;
import br.ueg.sgo.model.Gasto;
import br.ueg.sgo.model.OrdemCompra;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Pagamento;
import br.ueg.sgo.model.PedidoOrcamento;
import br.ueg.sgo.model.CategoriaDespesa;
import br.ueg.sgo.model.StatusPrestacao;
import br.ueg.sgo.model.CategoriaGasto;
import br.ueg.sgo.model.OrigemGasto;
import br.ueg.sgo.model.DestinatarioTipo;
import br.ueg.sgo.model.StatusPedido;
import br.ueg.sgo.model.OrigemPagamento;
import br.ueg.sgo.model.StatusPagamento;
import br.ueg.sgo.model.TipoPagamento;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.model.StatusDiaria;
import br.ueg.sgo.model.StatusOrdem;
import br.ueg.sgo.model.StatusUsuario;
import br.ueg.sgo.model.TipoDocumento;
import br.ueg.sgo.repository.DiariaRepository;
import br.ueg.sgo.repository.GastoRepository;
import br.ueg.sgo.repository.OrdemRepository;
import br.ueg.sgo.repository.ObraRepository;
import br.ueg.sgo.repository.PagamentoRepository;
import br.ueg.sgo.repository.PedidoRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class PagamentoService {

    private final PagamentoRepository pagamentos;
    private final DiariaRepository diarias;
    private final OrdemRepository ordens;
    private final PedidoRepository pedidos;
    private final GastoRepository gastos;
    private final LocacaoFerramentaService locacoes;
    private final AcessoService acesso;
    private final AuditoriaService auditoria;
    private final ObraRepository obras;

    public PagamentoService(PagamentoRepository pagamentos,
                            DiariaRepository diarias,
                            OrdemRepository ordens,
                            PedidoRepository pedidos,
                            GastoRepository gastos,
                            LocacaoFerramentaService locacoes,
                            AcessoService acesso,
                            AuditoriaService auditoria,
                            ObraRepository obras) {
        this.pagamentos = pagamentos;
        this.diarias = diarias;
        this.ordens = ordens;
        this.pedidos = pedidos;
        this.gastos = gastos;
        this.locacoes = locacoes;
        this.acesso = acesso;
        this.auditoria = auditoria;
        this.obras = obras;
    }

    @Transactional(readOnly = true)
    public Obra buscarObra(Sessao sessao, Long obraId) {
        acesso.exigirAcao(sessao, Permissao.PAGAMENTOS, Perfil.FINANCEIRO, Perfil.ADMIN, Perfil.GESTOR);
        acesso.exigirObra(sessao, obraId);
        return obras.findById(obraId)
                .orElseThrow(() -> new NaoEncontradoException("obra não encontrada"));
    }

    public record PagamentoView(Long id, Long obraId, TipoPagamento tipo, String favorecido,
                                String chavePix, java.math.BigDecimal valor,
                                LocalDate periodoInicio, LocalDate periodoFim,
                                LocalDateTime criadoEm, LocalDateTime pagoEm,
                                StatusPagamento status, boolean podePagar) {
    }

    @Transactional(readOnly = true)
    public List<PagamentoView> listar(Sessao sessao, TipoPagamento tipo, StatusPagamento status,
                                      Long obraId, LocalDate inicio, LocalDate fim) {
        acesso.exigirAcao(sessao, Permissao.PAGAMENTOS, Perfil.FINANCEIRO, Perfil.ADMIN, Perfil.GESTOR);
        if (obraId != null) {
            acesso.exigirObra(sessao, obraId);
        }
        boolean podeVerPix = sessao.podeVerPix();

        return pagamentos.buscar(tipo, status, obraId,
                        inicio == null ? null : inicio.atStartOfDay(),
                        fim == null ? null : fim.plusDays(1).atStartOfDay())
                .stream()
                .filter(p -> sessao.temObra(p.getObra().getId()))
                .map(p -> new PagamentoView(
                        p.getId(), p.getObra().getId(), p.getTipo(), p.getFavorecidoNome(),
                        podeVerPix ? p.getChavePix() : null,
                        p.getValor(), p.getPeriodoInicio(), p.getPeriodoFim(),
                        p.getCriadoEm(), p.getPagoEm(), p.getStatus(),
                        sessao.isAdmin() || sessao.perfil() == Perfil.FINANCEIRO
                                || (sessao.perfil() == Perfil.USUARIO
                                && sessao.temPermissao(Permissao.PAGAMENTOS))))
                .toList();
    }

    @Transactional
    public void excluir(Sessao sessao, Long pagamentoId) {
        acesso.exigirAcao(sessao, Permissao.PAGAMENTOS, Perfil.FINANCEIRO, Perfil.ADMIN);

        Pagamento pagamento = pagamentos.findById(pagamentoId)
                .orElseThrow(() -> new NaoEncontradoException("pagamento não encontrado"));
        acesso.exigirObra(sessao, pagamento.getObra().getId());

        StatusPagamento statusAnterior = pagamento.getStatus();
        if (statusAnterior == StatusPagamento.PAGO) {
            excluirGastosDoPagamento(pagamentoId);
        }

        if (pagamento.getTipo() == TipoPagamento.DIARIA) {
            List<Diaria> vinculadas = diarias.findByPagamentoId(pagamentoId);
            if (!vinculadas.isEmpty()) {
                for (Diaria diaria : vinculadas) {
                    StatusDiaria anterior = diaria.getStatus();
                    diaria.setStatus(StatusDiaria.ABERTA);
                    diaria.setPagamento(null);
                    auditoria.registrar("DIARIA", diaria.getId(), "status",
                            anterior, StatusDiaria.ABERTA, sessao.usuarioId());
                }
                diarias.saveAll(vinculadas);
                diarias.flush();
            }
        } else if (pagamento.getTipo() == TipoPagamento.ORDEM_COMPRA
                && pagamento.getOrigemId() != null) {
            ordens.findById(pagamento.getOrigemId()).ifPresent(ordem -> {
                if (statusAnterior == StatusPagamento.PAGO && ordem.getLocacao() != null) {
                    locacoes.estornarPagamento(sessao, ordem.getLocacao().getId());
                }
                if (ordem.getStatus() == StatusOrdem.APROVADA
                        || ordem.getStatus() == StatusOrdem.PAGA) {
                    StatusOrdem anterior = ordem.getStatus();
                    ordem.setStatus(StatusOrdem.CRIADA);
                    ordens.save(ordem);
                    auditoria.registrar("ORDEM", ordem.getId(), "status",
                            anterior, StatusOrdem.CRIADA, sessao.usuarioId());
                }
                if (statusAnterior == StatusPagamento.PAGO) {
                    desfaturarPedido(ordem, sessao);
                }
            });
        }

        pagamentos.delete(pagamento);
        pagamentos.flush();
        auditoria.registrar("PAGAMENTO", pagamentoId, "exclusao",
                statusAnterior, null, sessao.usuarioId());
    }

    private void excluirGastosDoPagamento(Long pagamentoId) {
        List<Gasto> gerados = gastos.findByOrigemTipoAndOrigemId(OrigemGasto.PAGAMENTO, pagamentoId);
        if (!gerados.isEmpty()) {
            gastos.deleteAll(gerados);
            gastos.flush();
        }
    }

    /**
     * Desfaz o pagamento de uma solicitação ou diária sem excluir o registro:
     * remove o gasto gerado, devolve diárias/locações ao estado anterior, a
     * solicitação volta para APROVADA e o pagamento retorna a PENDENTE.
     */
    @Transactional
    public void estornar(Sessao sessao, Long pagamentoId) {
        Pagamento pagamento = pagamentos.findById(pagamentoId)
                .orElseThrow(() -> new NaoEncontradoException("pagamento não encontrado"));
        acesso.exigirObra(sessao, pagamento.getObra().getId());

        if (pagamento.getStatus() != StatusPagamento.PAGO) {
            throw new RegraNegocioException("pagamento não está pago");
        }

        excluirGastosDoPagamento(pagamentoId);

        if (pagamento.getTipo() == TipoPagamento.DIARIA) {
            List<Diaria> vinculadas = diarias.findByPagamentoId(pagamentoId);
            if (!vinculadas.isEmpty()) {
                for (Diaria diaria : vinculadas) {
                    StatusDiaria anterior = diaria.getStatus();
                    diaria.setStatus(StatusDiaria.ABERTA);
                    diaria.setPagamento(null);
                    auditoria.registrar("DIARIA", diaria.getId(), "status",
                            anterior, StatusDiaria.ABERTA, sessao.usuarioId());
                }
                diarias.saveAll(vinculadas);
                diarias.flush();
            }
        } else if (pagamento.getTipo() == TipoPagamento.ORDEM_COMPRA
                && pagamento.getOrigemId() != null) {
            ordens.findById(pagamento.getOrigemId()).ifPresent(ordem -> {
                if (ordem.getLocacao() != null) {
                    locacoes.estornarPagamento(sessao, ordem.getLocacao().getId());
                }
                if (ordem.getStatus() == StatusOrdem.PAGA) {
                    StatusOrdem anterior = ordem.getStatus();
                    ordem.setStatus(StatusOrdem.APROVADA);
                    ordens.save(ordem);
                    auditoria.registrar("ORDEM", ordem.getId(), "status",
                            anterior, StatusOrdem.APROVADA, sessao.usuarioId());
                }
                desfaturarPedido(ordem, sessao);
            });
        }

        pagamento.setStatus(StatusPagamento.PENDENTE);
        pagamento.setPagoEm(null);
        pagamentos.save(pagamento);
        auditoria.registrar("PAGAMENTO", pagamentoId, "status",
                StatusPagamento.PAGO, StatusPagamento.PENDENTE, sessao.usuarioId());
    }

    @Transactional
    public Gasto pagar(Sessao sessao, Long pagamentoId) {
        return pagar(sessao, pagamentoId, null);
    }

    /**
     * Realiza o pagamento pendente. A data informada é a data efetiva do
     * pagamento (usada em pagoEm e na data do gasto gerado); quando vazia,
     * usa a data atual. A data não pode ser futura.
     */
    @Transactional
    public Gasto pagar(Sessao sessao, Long pagamentoId, LocalDate dataPagamento) {
        acesso.exigirAcao(sessao, Permissao.PAGAMENTOS, Perfil.FINANCEIRO, Perfil.ADMIN);

        Pagamento pagamento = pagamentos.findById(pagamentoId)
                .orElseThrow(() -> new NaoEncontradoException("pagamento não encontrado"));
        acesso.exigirObra(sessao, pagamento.getObra().getId());

        LocalDate data = dataPagamento == null ? LocalDate.now() : dataPagamento;
        if (data.isAfter(LocalDate.now())) {
            throw new RegraNegocioException("a data do pagamento não pode ser futura");
        }

        LocalDateTime pagoEm = data.equals(LocalDate.now())
                ? LocalDateTime.now()
                : data.atStartOfDay();
        int alterados = pagamentos.marcarPago(pagamentoId, pagoEm);
        if (alterados == 0) {
            throw new RegraNegocioException("pagamento já pago");
        }
        pagamento = pagamentos.findById(pagamentoId).orElseThrow();

        Gasto gasto;
        if (pagamento.getTipo() == TipoPagamento.DIARIA) {
            gasto = novoGasto(pagamento, data);
            gasto.setCategoria(CategoriaGasto.DIARIA);
            gasto.setDescricao("Pagamento de diárias - " + pagamento.getFavorecidoNome());
            for (Diaria diaria : diarias.findByPagamentoId(pagamentoId)) {
                diaria.setStatus(StatusDiaria.PAGA);
                diarias.save(diaria);
                auditoria.registrar("DIARIA", diaria.getId(), "status",
                        StatusDiaria.FECHADA, StatusDiaria.PAGA, sessao.usuarioId());
            }
            gasto = gastos.save(gasto);
        } else {
            OrdemCompra ordem = pagamento.getOrigemId() == null
                    ? null
                    : ordens.findById(pagamento.getOrigemId()).orElse(null);
            if (ordem != null && ordem.getLocacao() != null) {
                StatusOrdem anterior = ordem.getStatus();
                ordem.setStatus(StatusOrdem.PAGA);
                ordens.save(ordem);
                faturarPedido(ordem, sessao);
                auditoria.registrar("ORDEM", ordem.getId(), "status",
                        anterior, StatusOrdem.PAGA, sessao.usuarioId());
                gasto = locacoes.registrarPagamento(sessao, ordem.getLocacao().getId(), data);
            } else {
                gasto = novoGasto(pagamento, data);
                gasto.setCategoria(CategoriaGasto.COMPRA);
                gasto.setFornecedorNome(ordem != null
                        ? ordem.getFornecedor().getNome()
                        : pagamento.getFavorecidoNome());
                if (ordem != null) {
                    StatusOrdem anterior = ordem.getStatus();
                    ordem.setStatus(StatusOrdem.PAGA);
                    ordens.save(ordem);
                    faturarPedido(ordem, sessao);
                    auditoria.registrar("ORDEM", ordem.getId(), "status",
                            anterior, StatusOrdem.PAGA, sessao.usuarioId());
                    gasto.setDescricao("Ordem de compra " + ordem.getNumero());
                } else {
                    gasto.setDescricao("Ordem de compra");
                }
                gasto = gastos.save(gasto);
            }
        }

        auditoria.registrar("PAGAMENTO", pagamentoId, "status",
                StatusPagamento.PENDENTE, StatusPagamento.PAGO, sessao.usuarioId());
        return gasto;
    }

    /**
     * Pedido de orçamento que originou a solicitação passa a PEDIDO_FATURADO
     * quando o pagamento correspondente é confirmado.
     */
    private void faturarPedido(OrdemCompra ordem, Sessao sessao) {
        if (ordem.getPedido() == null) {
            return;
        }
        PedidoOrcamento pedido = ordem.getPedido();
        StatusPedido anterior = pedido.getStatus();
        if (anterior == StatusPedido.PEDIDO_FATURADO) {
            return;
        }
        pedido.setStatus(StatusPedido.PEDIDO_FATURADO);
        pedidos.save(pedido);
        auditoria.registrar("PEDIDO", pedido.getId(), "status",
                anterior, StatusPedido.PEDIDO_FATURADO, sessao.usuarioId());
    }

    /**
     * Quando o pagamento da solicitação é estornado, o pedido de orçamento que
     * a originou deixa de estar faturado e volta para "Solicitação gerada".
     */
    private void desfaturarPedido(OrdemCompra ordem, Sessao sessao) {
        if (ordem.getPedido() == null) {
            return;
        }
        PedidoOrcamento pedido = ordem.getPedido();
        if (pedido.getStatus() != StatusPedido.PEDIDO_FATURADO) {
            return;
        }
        pedido.setStatus(StatusPedido.VIROU_ORDEM);
        pedidos.save(pedido);
        auditoria.registrar("PEDIDO", pedido.getId(), "status",
                StatusPedido.PEDIDO_FATURADO, StatusPedido.VIROU_ORDEM, sessao.usuarioId());
    }

    private Gasto novoGasto(Pagamento pagamento, LocalDate data) {
        Gasto gasto = new Gasto();
        gasto.setObra(pagamento.getObra());
        gasto.setValor(pagamento.getValor());
        gasto.setData(data);
        gasto.setOrigemTipo(OrigemGasto.PAGAMENTO);
        gasto.setOrigemId(pagamento.getId());
        return gasto;
    }
}
