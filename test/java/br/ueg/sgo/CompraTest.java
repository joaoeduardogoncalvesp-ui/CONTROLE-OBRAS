package br.ueg.sgo;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Fornecedor;
import br.ueg.sgo.model.OrdemCompra;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Pagamento;
import br.ueg.sgo.model.PedidoOrcamento;
import br.ueg.sgo.model.DestinatarioTipo;
import br.ueg.sgo.model.StatusOrdem;
import br.ueg.sgo.model.StatusPagamento;
import br.ueg.sgo.model.StatusPedido;
import br.ueg.sgo.service.PedidoService;
import br.ueg.sgo.exception.RegraNegocioException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CompraTest extends TesteBase {

    private List<PedidoService.ItemPedido> itens() {
        return List.of(
                new PedidoService.ItemPedido("Cimento CP II", new BigDecimal("20"), "SC", "obra"),
                new PedidoService.ItemPedido("Areia média", new BigDecimal("3"), "M3", null));
    }

    private PedidoOrcamento novoPedido(Sessao sessao, Obra obra, Fornecedor fornecedor) {
        return pedidoService.criarPedido(sessao, obra.getId(), DestinatarioTipo.FORNECEDOR,
                fornecedor.getId(), null, null, itens());
    }

    @Test
    @DisplayName("CT-IMP-90 - pedido guarda e atualiza os dados do solicitante")
    void dadosDoSolicitante() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");

        PedidoOrcamento pedido = pedidoService.criarPedido(almox, obra.getId(),
                DestinatarioTipo.FORNECEDOR, fornecedor.getId(), null, null,
                "Fulano de Tal", "62999990000", itens());

        assertThat(pedido.getSolicitanteNome()).isEqualTo("Fulano de Tal");
        assertThat(pedido.getSolicitanteTelefone()).isEqualTo("62999990000");

        PedidoOrcamento atualizado = pedidoService.atualizarPedido(almox, pedido.getId(),
                DestinatarioTipo.FORNECEDOR, fornecedor.getId(), null, null,
                "Ciclano", "62988887777", itens());

        assertThat(atualizado.getSolicitanteNome()).isEqualTo("Ciclano");
        assertThat(atualizado.getSolicitanteTelefone()).isEqualTo("62988887777");
    }

    @Test
    @DisplayName("CT-IMP-36 - pedido sem itens é recusado")
    void pedidoSemItens() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");

        assertThatThrownBy(() -> pedidoService.criarPedido(almox, obra.getId(),
                DestinatarioTipo.FORNECEDOR, fornecedor.getId(), null, null, List.of()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("ao menos um item");
    }

    @Test
    @DisplayName("CT-IMP-37 - fornecedor sem contato não entra em novo pedido")
    void fornecedorSemContato() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Sem Contato", "11222333000181");
        fornecedor.setTelefone(null);
        fornecedor.setEmail(null);
        fornecedores.save(fornecedor);

        assertThatThrownBy(() -> novoPedido(almox, obra, fornecedor))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("sem contato");
    }

    @Test
    @DisplayName("CT-IMP-38 - pedidos recebem PO sequencial")
    void numeracaoDePedidos() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");

        PedidoOrcamento primeiro = novoPedido(almox, obra, fornecedor);
        PedidoOrcamento segundo = novoPedido(almox, obra, fornecedor);

        assertThat(primeiro.getNumero()).isEqualTo("PO-0001");
        assertThat(segundo.getNumero()).isEqualTo("PO-0002");
    }

    @Test
    @DisplayName("CT-IMP-39 - pedido ENVIADO pode ser cancelado")
    void cancelarPedidoEnviado() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);

        pedidoService.cancelarPedido(almox, pedido.getId());

        assertThat(jdbc.queryForObject("select status from pedido_orcamento where id = ?",
                String.class, pedido.getId())).isEqualTo("CANCELADO");
    }

    @Test
    @DisplayName("CT-IMP-40 - pedido que virou ordem não pode ser cancelado (D03)")
    void cancelarPedidoQueVirouOrdem() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);

        ordemService.criarOrdem(almox, obra.getId(), pedido.getId(), null,
                new BigDecimal("1200.00"), null, null);

        assertThatThrownBy(() -> pedidoService.cancelarPedido(almox, pedido.getId()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("somente pedido ENVIADO");
    }

    @Test
    @DisplayName("CT-IMP-41 - pedido vira ordem copiando fornecedor e mantendo número único")
    void pedidoViraOrdem() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);

        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), pedido.getId(), null,
                new BigDecimal("1200.00"), null, null);

        assertThat(ordem.getNumero()).isEqualTo("N.001");
        assertThat(ordem.getFornecedor().getId()).isEqualTo(fornecedor.getId());
        assertThat(jdbc.queryForObject("select status from pedido_orcamento where id = ?",
                String.class, pedido.getId())).isEqualTo("VIROU_ORDEM");
    }

    @Test
    @DisplayName("CT-IMP-42 - ordem direta, sem pedido, também é numerada")
    void ordemDireta() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");

        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), null, fornecedor.getId(),
                new BigDecimal("450.00"), "/anexos/orcamento.pdf", "application/pdf");

        assertThat(ordem.getNumero()).isEqualTo("N.001");
        assertThat(ordem.getStatus()).isEqualTo(StatusOrdem.CRIADA);
        assertThat(ordem.getAnexoTipo()).isEqualTo("application/pdf");
    }

    @Test
    @DisplayName("CT-IMP-43 - aprovar ordem cria pagamento pendente")
    void aprovarCriaPagamento() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao gestor = gestor(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), null, fornecedor.getId(),
                new BigDecimal("450.00"), null, null);

        Pagamento pagamento = ordemService.aprovar(gestor, ordem.getId());

        assertThat(pagamento.getStatus()).isEqualTo(StatusPagamento.PENDENTE);
        assertThat(pagamento.getValor()).isEqualByComparingTo("450.00");
        assertThat(pagamento.getOrigemId()).isEqualTo(ordem.getId());
        assertThat(ordemService.buscarOrdem(gestor, ordem.getId()).getStatus())
                .isEqualTo(StatusOrdem.APROVADA);
    }

    @Test
    @DisplayName("CT-IMP-44 - cancelar ordem aprovada remove o pagamento pendente (D04)")
    void cancelarAprovadaRemovePagamento() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), null, fornecedor.getId(),
                new BigDecimal("450.00"), null, null);
        ordemService.aprovar(gestor, ordem.getId());

        ordemService.cancelar(gestor, ordem.getId());

        assertThat(ordemService.buscarOrdem(gestor, ordem.getId()).getStatus())
                .isEqualTo(StatusOrdem.CANCELADA);
        assertThat(pagamentoService.listar(financeiro, null, null, obra.getId(), null, null)).isEmpty();
    }

    @Test
    @DisplayName("CT-IMP-45 - cancelar solicitação paga estorna o pagamento e mantém APROVADA")
    void cancelarOrdemPaga() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), null, fornecedor.getId(),
                new BigDecimal("450.00"), null, null);
        Pagamento pagamento = ordemService.aprovar(gestor, ordem.getId());
        pagamentoService.pagar(financeiro, pagamento.getId());

        ordemService.cancelar(gestor, ordem.getId());

        assertThat(ordemService.buscarOrdem(gestor, ordem.getId()).getStatus())
                .isEqualTo(StatusOrdem.APROVADA);
        assertThat(pagamentoService.listar(financeiro, null, null, obra.getId(), null, null))
                .singleElement()
                .satisfies(view -> {
                    assertThat(view.status()).isEqualTo(StatusPagamento.PENDENTE);
                    assertThat(view.pagoEm()).isNull();
                });
        assertThat(jdbc.queryForObject(
                "select count(*) from gasto where origem_tipo = 'PAGAMENTO' and origem_id = ?",
                Integer.class, pagamento.getId())).isZero();
    }

    @Test
    @DisplayName("CT-IMP-136 - cancelar solicitação paga devolve o pedido para solicitação gerada")
    void cancelarSolicitacaoPagaDesfaturaPedido() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao financeiro = financeiro(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);
        ordemService.criarOrdem(almox, obra.getId(), pedido.getId(), null,
                new BigDecimal("1200.00"), null, null);
        OrdemCompra ordem = ordemService.listarOrdens(almox, obra.getId()).stream()
                .filter(o -> o.getPedido() != null && o.getPedido().getId().equals(pedido.getId()))
                .findFirst().orElseThrow();
        Pagamento pagamento = ordemService.aprovar(financeiro, ordem.getId());
        pagamentoService.pagar(financeiro, pagamento.getId());
        assertThat(pedidoService.buscarPedido(almox, pedido.getId()).getStatus())
                .isEqualTo(StatusPedido.PEDIDO_FATURADO);

        ordemService.cancelar(gestor(obra), ordem.getId());

        assertThat(pedidoService.buscarPedido(almox, pedido.getId()).getStatus())
                .isEqualTo(StatusPedido.VIROU_ORDEM);
        assertThat(ordemService.buscarOrdem(almox, ordem.getId()).getStatus())
                .isEqualTo(StatusOrdem.APROVADA);
    }

    @Test
    @DisplayName("CT-IMP-46 - anexo pode ser trocado e removido enquanto a ordem não foi paga")
    void trocaERemocaoDeAnexo() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), null, fornecedor.getId(),
                new BigDecimal("450.00"), null, null);

        OrdemCompra comAnexo = ordemService.trocarAnexo(almox, ordem.getId(),
                "/anexos/novo.pdf", "application/pdf");
        OrdemCompra semAnexo = ordemService.removerAnexo(almox, ordem.getId());

        assertThat(comAnexo.getAnexoCaminho()).isEqualTo("/anexos/novo.pdf");
        assertThat(semAnexo.getAnexoCaminho()).isNull();
    }

    @Test
    @DisplayName("CT-IMP-47 - ordem paga não permite troca de anexo")
    void anexoDeOrdemPaga() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), null, fornecedor.getId(),
                new BigDecimal("450.00"), null, null);
        Pagamento pagamento = ordemService.aprovar(gestor, ordem.getId());
        pagamentoService.pagar(financeiro, pagamento.getId());

        assertThatThrownBy(() -> ordemService.trocarAnexo(almox, ordem.getId(), "/x.pdf", "application/pdf"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("paga");
    }

    @Test
    @DisplayName("CT-IMP-49 - pedido ENVIADO pode ser editado e tem os itens substituídos")
    void editarPedidoEnviado() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);

        PedidoOrcamento atualizado = pedidoService.atualizarPedido(almox, pedido.getId(),
                DestinatarioTipo.AVULSO, null, "Destino novo", "62999990000",
                List.of(new PedidoService.ItemPedido("Areia", new BigDecimal("5"), "M3", "Lavada")));

        assertThat(atualizado.getDestinatarioTipo()).isEqualTo(DestinatarioTipo.AVULSO);
        assertThat(atualizado.getDestinatarioNome()).isEqualTo("Destino novo");
        assertThat(atualizado.getFornecedor()).isNull();
        assertThat(atualizado.getItens()).extracting("descricao").containsExactly("Areia");
        assertThat(jdbc.queryForObject("select count(*) from pedido_item where pedido_id = ?",
                Integer.class, pedido.getId())).isEqualTo(1);
    }

    @Test
    @DisplayName("CT-IMP-50 - pedido ENVIADO pode ser excluído com seus itens")
    void excluirPedidoEnviado() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);

        pedidoService.excluirPedido(almox, pedido.getId());

        assertThat(jdbc.queryForObject("select count(*) from pedido_orcamento where id = ?",
                Integer.class, pedido.getId())).isZero();
        assertThat(jdbc.queryForObject("select count(*) from pedido_item where pedido_id = ?",
                Integer.class, pedido.getId())).isZero();
    }

    @Test
    @DisplayName("CT-IMP-51 - pedido cancelado pode ser excluído")
    void excluirPedidoCancelado() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);
        pedidoService.cancelarPedido(almox, pedido.getId());

        pedidoService.excluirPedido(almox, pedido.getId());

        assertThat(pedidoService.listarPedidos(almox, obra.getId())).isEmpty();
    }

    @Test
    @DisplayName("CT-IMP-93 - solicitação pode ser excluída e libera o pedido de origem")
    void excluirOrdem() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao gestor = gestor(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);
        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), pedido.getId(), null,
                new BigDecimal("1200.00"), null, null);

        ordemService.excluir(gestor, ordem.getId());

        assertThat(ordemService.listarOrdens(gestor, obra.getId())).isEmpty();
        assertThat(pedidoService.buscarPedido(almox, pedido.getId()).getStatus())
                .isEqualTo(StatusPedido.ENVIADO);
    }

    @Test
    @DisplayName("CT-IMP-134 - pedido avulso pode ser criado sem nome e contato do destinatário")
    void pedidoAvulsoSemDadosDoDestinatario() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);

        PedidoOrcamento pedido = pedidoService.criarPedido(almox, obra.getId(),
                DestinatarioTipo.AVULSO, null, null, null, itens());

        assertThat(pedido.getId()).isNotNull();
        assertThat(pedido.getDestinatarioTipo()).isEqualTo(DestinatarioTipo.AVULSO);
        assertThat(pedido.getDestinatarioNome()).isNull();
        assertThat(pedido.getContato()).isNull();
        assertThat(pedido.getItens()).hasSize(2);
    }

    @Test
    @DisplayName("CT-IMP-131 - solicitação cancelada pode ser reativada")
    void reativarSolicitacaoCancelada() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao gestor = gestor(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), null, fornecedor.getId(),
                new BigDecimal("500.00"), null, null);
        ordemService.cancelar(gestor, ordem.getId());

        OrdemCompra reativada = ordemService.reativar(gestor, ordem.getId());

        assertThat(reativada.getStatus()).isEqualTo(StatusOrdem.CRIADA);
        assertThat(ordemService.atualizar(gestor, ordem.getId(), fornecedor.getId(),
                new BigDecimal("600.00")).getValorTotal()).isEqualByComparingTo("600.00");
    }

    @Test
    @DisplayName("CT-IMP-132 - reativar solicitação que veio de pedido mantém o pedido vinculado")
    void reativarSolicitacaoMantemPedido() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao gestor = gestor(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);
        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), pedido.getId(), null,
                new BigDecimal("1200.00"), null, null);
        ordemService.cancelar(gestor, ordem.getId());

        ordemService.reativar(gestor, ordem.getId());

        assertThat(ordemService.buscarOrdem(gestor, ordem.getId()).getStatus())
                .isEqualTo(StatusOrdem.CRIADA);
        assertThat(pedidoService.buscarPedido(gestor, pedido.getId()).getStatus())
                .isEqualTo(StatusPedido.VIROU_ORDEM);
    }

    @Test
    @DisplayName("CT-IMP-133 - somente solicitação cancelada pode ser reativada")
    void reativarSolicitacaoNaoCancelada() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), null, fornecedor.getId(),
                new BigDecimal("500.00"), null, null);
        ordemService.aprovar(financeiro, ordem.getId());

        assertThatThrownBy(() -> ordemService.reativar(gestor, ordem.getId()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("cancelada");
    }

    @Test
    @DisplayName("CT-IMP-129 - excluir pedido que gerou solicitação cancela a solicitação pendente")
    void excluirPedidoQueGerouSolicitacao() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao gestor = gestor(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);
        ordemService.criarOrdem(almox, obra.getId(), pedido.getId(), null,
                new BigDecimal("1200.00"), null, null);

        pedidoService.excluirPedido(gestor, pedido.getId());

        assertThat(pedidoService.listarPedidos(gestor, obra.getId())).isEmpty();
        assertThat(ordemService.listarOrdens(gestor, obra.getId())).singleElement()
                .extracting(OrdemCompra::getStatus)
                .isEqualTo(StatusOrdem.CANCELADA);
    }

    @Test
    @DisplayName("CT-IMP-130 - pedido faturado não pode ser excluído")
    void excluirPedidoFaturado() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao financeiro = financeiro(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);
        ordemService.criarOrdem(almox, obra.getId(), pedido.getId(), null,
                new BigDecimal("1200.00"), null, null);
        OrdemCompra ordem = ordemService.listarOrdens(almox, obra.getId()).getFirst();
        Pagamento pagamento = ordemService.aprovar(financeiro, ordem.getId());
        pagamentoService.pagar(financeiro, pagamento.getId());

        assertThatThrownBy(() -> pedidoService.excluirPedido(financeiro, pedido.getId()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("faturado");
    }

    @Test
    @DisplayName("CT-IMP-127 - pedido cancelado pode ser reativado e volta a ficar disponível")
    void reativarPedidoCancelado() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);
        pedidoService.cancelarPedido(almox, pedido.getId());

        PedidoOrcamento reativado = pedidoService.reativarPedido(almox, pedido.getId());

        assertThat(reativado.getStatus()).isEqualTo(StatusPedido.ENVIADO);
        assertThat(pedidoService.buscarPedido(almox, pedido.getId()).getStatus())
                .isEqualTo(StatusPedido.ENVIADO);
        ordemService.criarOrdem(almox, obra.getId(), pedido.getId(), null,
                new BigDecimal("1200.00"), null, null);
        assertThat(pedidoService.buscarPedido(almox, pedido.getId()).getStatus())
                .isEqualTo(StatusPedido.VIROU_ORDEM);
    }

    @Test
    @DisplayName("CT-IMP-128 - reativar pedido já disponível é idempotente")
    void reativarPedidoJaDisponivel() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);

        PedidoOrcamento reativado = pedidoService.reativarPedido(almox, pedido.getId());

        assertThat(reativado.getStatus()).isEqualTo(StatusPedido.ENVIADO);
    }

    @Test
    @DisplayName("CT-IMP-128b - pedido faturado não pode ser reativado")
    void reativarPedidoFaturado() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao financeiro = financeiro(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);
        ordemService.criarOrdem(almox, obra.getId(), pedido.getId(), null,
                new BigDecimal("1200.00"), null, null);
        OrdemCompra ordem = ordemService.listarOrdens(almox, obra.getId()).getFirst();
        Pagamento pagamento = ordemService.aprovar(financeiro, ordem.getId());
        pagamentoService.pagar(financeiro, pagamento.getId());

        assertThatThrownBy(() -> pedidoService.reativarPedido(financeiro, pedido.getId()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("cancelado");
    }

    @Test
    @DisplayName("CT-IMP-126 - assunto pode ser informado e editado na solicitação")
    void assuntoDaSolicitacao() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), null, fornecedor.getId(),
                new BigDecimal("300.00"), null, null, null, null, "Compra mensal");

        assertThat(ordem.getAssunto()).isEqualTo("Compra mensal");

        OrdemCompra atualizada = ordemService.atualizar(almox, ordem.getId(), fornecedor.getId(),
                new BigDecimal("300.00"), null, "Compra de fim de mês");

        assertThat(atualizada.getAssunto()).isEqualTo("Compra de fim de mês");
    }

    @Test
    @DisplayName("CT-IMP-94 - solicitação CRIADA pode ter fornecedor e valor editados")
    void editarOrdem() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), null, fornecedor.getId(),
                new BigDecimal("100.00"), null, null);

        OrdemCompra atualizada = ordemService.atualizar(almox, ordem.getId(),
                fornecedor.getId(), new BigDecimal("250.00"));

        assertThat(atualizada.getValorTotal()).isEqualByComparingTo("250.00");
        assertThat(atualizada.getFornecedor().getId()).isEqualTo(fornecedor.getId());
    }

    @Test
    @DisplayName("CT-IMP-52 - pedido enviado para pagamento continua editável e atualiza a solicitação")
    void editarPedidoQueVirouOrdem() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);
        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), pedido.getId(), null,
                new BigDecimal("1200.00"), null, null);

        PedidoOrcamento editado = pedidoService.atualizarPedido(almox, pedido.getId(),
                DestinatarioTipo.AVULSO, null, "Novo", "62999990000", itens());

        assertThat(editado.getStatus()).isEqualTo(StatusPedido.VIROU_ORDEM);
        assertThat(jdbc.queryForObject("select destinatario_nome from pedido_orcamento where id = ?",
                String.class, pedido.getId())).isEqualTo("Novo");
        assertThat(ordemService.buscarOrdem(almox, ordem.getId()).getStatus())
                .isEqualTo(StatusOrdem.CRIADA);
        assertThat(ordemService.buscarOrdem(almox, ordem.getId()).getDescricao())
                .contains("Cimento CP II")
                .contains("Areia média");
    }

    @Test
    @DisplayName("CT-IMP-124 - pedido fica FATURADO quando a solicitação é paga")
    void pedidoFaturadoAoPagarSolicitacao() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao financeiro = financeiro(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);
        ordemService.criarOrdem(almox, obra.getId(), pedido.getId(), null,
                new BigDecimal("1200.00"), null, null);

        assertThat(pedidoService.buscarPedido(almox, pedido.getId()).getStatus())
                .isEqualTo(StatusPedido.VIROU_ORDEM);

        OrdemCompra ordem = ordemService.listarOrdens(almox, obra.getId()).stream()
                .filter(o -> o.getPedido() != null && o.getPedido().getId().equals(pedido.getId()))
                .findFirst().orElseThrow();
        Pagamento pagamento = ordemService.aprovar(financeiro, ordem.getId());
        pagamentoService.pagar(financeiro, pagamento.getId());

        assertThat(pedidoService.buscarPedido(almox, pedido.getId()).getStatus())
                .isEqualTo(StatusPedido.PEDIDO_FATURADO);
    }

    @Test
    @DisplayName("CT-IMP-125 - pedido faturado não pode ser editado")
    void editarPedidoFaturado() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao financeiro = financeiro(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);
        ordemService.criarOrdem(almox, obra.getId(), pedido.getId(), null,
                new BigDecimal("1200.00"), null, null);
        OrdemCompra ordem = ordemService.listarOrdens(almox, obra.getId()).stream()
                .filter(o -> o.getPedido() != null && o.getPedido().getId().equals(pedido.getId()))
                .findFirst().orElseThrow();
        Pagamento pagamento = ordemService.aprovar(financeiro, ordem.getId());
        pagamentoService.pagar(financeiro, pagamento.getId());

        assertThatThrownBy(() -> pedidoService.atualizarPedido(almox, pedido.getId(),
                DestinatarioTipo.AVULSO, null, "Novo", "62999990000", itens()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("faturado");
    }

    @Test
    @DisplayName("CT-IMP-99 - pedido cancelado não pode ser editado")
    void editarPedidoCancelado() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");
        PedidoOrcamento pedido = novoPedido(almox, obra, fornecedor);
        pedidoService.cancelarPedido(almox, pedido.getId());

        assertThatThrownBy(() -> pedidoService.atualizarPedido(almox, pedido.getId(),
                DestinatarioTipo.AVULSO, null, "Novo", "62999990000", itens()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("cancelado");
    }

    @Test
    @DisplayName("CT-IMP-48 - numeração N.001 é única mesmo com criação concorrente (RN05)")
    void numeracaoUnicaSobConcorrencia() throws Exception {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Depósito Central", "11222333000181");

        int total = 8;
        Set<String> numeros = ConcurrentHashMap.newKeySet();
        CountDownLatch inicio = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(total);

        for (int i = 0; i < total; i++) {
            pool.submit(() -> {
                try {
                    inicio.await();
                    OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), null,
                            fornecedor.getId(), new BigDecimal("100.00"), null, null);
                    numeros.add(ordem.getNumero());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
        }
        inicio.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(60, TimeUnit.SECONDS)).isTrue();

        assertThat(numeros).hasSize(total);
        assertThat(jdbc.queryForObject("select count(*) from ordem_compra", Integer.class)).isEqualTo(total);
    }
}
