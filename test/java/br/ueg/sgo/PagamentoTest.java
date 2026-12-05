package br.ueg.sgo;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Funcionario;
import br.ueg.sgo.model.Gasto;
import br.ueg.sgo.model.OrdemCompra;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Pagamento;
import br.ueg.sgo.model.CategoriaGasto;
import br.ueg.sgo.model.RecorrenciaLocacao;
import br.ueg.sgo.model.StatusDiaria;
import br.ueg.sgo.model.StatusLocacao;
import br.ueg.sgo.model.StatusOrdem;
import br.ueg.sgo.model.StatusPagamento;
import br.ueg.sgo.model.TipoPagamento;
import br.ueg.sgo.exception.AcessoNegadoException;
import br.ueg.sgo.service.GastoService;
import br.ueg.sgo.service.LocacaoFerramentaService;
import br.ueg.sgo.service.PagamentoService;
import br.ueg.sgo.exception.RegraNegocioException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PagamentoTest extends TesteBase {

    private final LocalDate ontem = LocalDate.now().minusDays(1);

    private Pagamento pagamentoDeDiaria(Obra obra) {
        Funcionario funcionario = funcionario(obra);
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        diariaService.lancar(gestor, funcionario.getId(), ontem, null, BigDecimal.ZERO, null);
        return diariaService.fechar(financeiro, funcionario.getId(), ontem, ontem);
    }

    @Test
    @DisplayName("CT-IMP-28 - pagar diárias gera gasto e marca diárias como PAGA")
    void pagarDiarias() {
        Obra obra = obra("Obra A");
        Pagamento pagamento = pagamentoDeDiaria(obra);
        Sessao financeiro = financeiro(obra);

        Gasto gasto = pagamentoService.pagar(financeiro, pagamento.getId());

        assertThat(gasto.getCategoria()).isEqualTo(CategoriaGasto.DIARIA);
        assertThat(gasto.getValor()).isEqualByComparingTo("150.00");
        assertThat(gasto.getOrigemId()).isEqualTo(pagamento.getId());
        assertThat(diariaService.historico(financeiro,
                funcionarios.findAll().getFirst().getId(), ontem, ontem))
                .allMatch(d -> d.getStatus() == StatusDiaria.PAGA);
        assertThat(pagamentoService.listar(financeiro, TipoPagamento.DIARIA, null, obra.getId(), null, null))
                .singleElement()
                .extracting(PagamentoService.PagamentoView::status)
                .isEqualTo(StatusPagamento.PAGO);
    }

    @Test
    @DisplayName("CT-IMP-122 - pagamento usa a data informada no gasto e em pagoEm")
    void pagarComDataEscolhida() {
        Obra obra = obra("Obra A");
        Pagamento pagamento = pagamentoDeDiaria(obra);
        Sessao financeiro = financeiro(obra);
        LocalDate dataPagamento = LocalDate.now().minusDays(5);

        Gasto gasto = pagamentoService.pagar(financeiro, pagamento.getId(), dataPagamento);

        assertThat(gasto.getData()).isEqualTo(dataPagamento);
        assertThat(jdbc.queryForObject("select cast(pago_em as date) from pagamento where id = ?",
                LocalDate.class, pagamento.getId())).isEqualTo(dataPagamento);
    }

    @Test
    @DisplayName("CT-IMP-123 - data de pagamento futura é recusada")
    void pagarComDataFutura() {
        Obra obra = obra("Obra A");
        Pagamento pagamento = pagamentoDeDiaria(obra);
        Sessao financeiro = financeiro(obra);

        assertThatThrownBy(() -> pagamentoService.pagar(financeiro, pagamento.getId(),
                LocalDate.now().plusDays(1)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("não pode ser futura");
        assertThat(pagamentoService.listar(financeiro, null, null, obra.getId(), null, null))
                .singleElement()
                .extracting(PagamentoService.PagamentoView::status)
                .isEqualTo(StatusPagamento.PENDENTE);
    }

    @Test
    @DisplayName("CT-IMP-29 - pagamento duplo é bloqueado e gera um único gasto")
    void pagamentoDuploBloqueado() {
        Obra obra = obra("Obra A");
        Pagamento pagamento = pagamentoDeDiaria(obra);
        Sessao financeiro = financeiro(obra);

        pagamentoService.pagar(financeiro, pagamento.getId());

        assertThatThrownBy(() -> pagamentoService.pagar(financeiro, pagamento.getId()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("já pago");

        assertThat(gastoService.listar(financeiro, obra.getId(), null, null, null).itens()).hasSize(1);
    }

    @Test
    @DisplayName("CT-IMP-30 - pagar ordem de compra gera gasto COMPRA e ordem PAGA")
    void pagarOrdem() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao financeiro = financeiro(obra);
        var fornecedor = fornecedor("Depósito Central", "11222333000181");

        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), null, fornecedor.getId(),
                new BigDecimal("890.00"), null, null);
        Pagamento pagamento = ordemService.aprovar(financeiro, ordem.getId());

        Gasto gasto = pagamentoService.pagar(financeiro, pagamento.getId());

        assertThat(gasto.getCategoria()).isEqualTo(CategoriaGasto.COMPRA);
        assertThat(gasto.getFornecedorNome()).isEqualTo("Depósito Central");
        assertThat(gasto.getDescricao()).contains(ordem.getNumero());
        assertThat(ordemService.buscarOrdem(financeiro, ordem.getId()).getStatus())
                .isEqualTo(StatusOrdem.PAGA);
    }

    @Test
    @DisplayName("CT-IMP-95 - excluir pagamento pendente de diária reabre as diárias")
    void excluirPagamentoDeDiaria() {
        Obra obra = obra("Obra A");
        Pagamento pagamento = pagamentoDeDiaria(obra);
        Sessao financeiro = financeiro(obra);

        pagamentoService.excluir(financeiro, pagamento.getId());

        assertThat(pagamentoService.listar(financeiro, null, null, obra.getId(), null, null)).isEmpty();
        assertThat(diariaService.historico(financeiro,
                funcionarios.findAll().getFirst().getId(), ontem, ontem))
                .allMatch(d -> d.getStatus() == StatusDiaria.ABERTA);
    }

    @Test
    @DisplayName("CT-IMP-96 - excluir pagamento pendente de solicitação devolve para CRIADA")
    void excluirPagamentoDeOrdem() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao financeiro = financeiro(obra);
        var fornecedor = fornecedor("Depósito Central", "11222333000181");

        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), null, fornecedor.getId(),
                new BigDecimal("890.00"), null, null);
        Pagamento pagamento = ordemService.aprovar(financeiro, ordem.getId());

        pagamentoService.excluir(financeiro, pagamento.getId());

        assertThat(pagamentoService.listar(financeiro, null, null, obra.getId(), null, null)).isEmpty();
        assertThat(ordemService.buscarOrdem(financeiro, ordem.getId()).getStatus())
                .isEqualTo(StatusOrdem.CRIADA);
    }

    @Test
    @DisplayName("CT-IMP-97 - excluir pagamento pago remove o gasto e reabre as diárias")
    void excluirPagamentoPago() {
        Obra obra = obra("Obra A");
        Pagamento pagamento = pagamentoDeDiaria(obra);
        Sessao financeiro = financeiro(obra);
        pagamentoService.pagar(financeiro, pagamento.getId());

        pagamentoService.excluir(financeiro, pagamento.getId());

        assertThat(pagamentoService.listar(financeiro, null, null, obra.getId(), null, null)).isEmpty();
        assertThat(gastoService.listar(financeiro, obra.getId(), null, null, null).itens()).isEmpty();
        assertThat(diariaService.historico(financeiro,
                funcionarios.findAll().getFirst().getId(), ontem, ontem))
                .allMatch(d -> d.getStatus() == StatusDiaria.ABERTA);
    }

    @Test
    @DisplayName("CT-IMP-98 - excluir pagamento pago de ordem remove o gasto e devolve para CRIADA")
    void excluirPagamentoPagoDeOrdem() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Sessao financeiro = financeiro(obra);
        var fornecedor = fornecedor("Depósito Central", "11222333000181");

        OrdemCompra ordem = ordemService.criarOrdem(almox, obra.getId(), null, fornecedor.getId(),
                new BigDecimal("890.00"), null, null);
        Pagamento pagamento = ordemService.aprovar(financeiro, ordem.getId());
        pagamentoService.pagar(financeiro, pagamento.getId());

        pagamentoService.excluir(financeiro, pagamento.getId());

        assertThat(pagamentoService.listar(financeiro, null, null, obra.getId(), null, null)).isEmpty();
        assertThat(gastoService.listar(financeiro, obra.getId(), null, null, null).itens()).isEmpty();
        assertThat(ordemService.buscarOrdem(financeiro, ordem.getId()).getStatus())
                .isEqualTo(StatusOrdem.CRIADA);
    }

    @Test
    @DisplayName("CT-IMP-99 - excluir pagamento pago de locação remove gasto e a próxima locação")
    void excluirPagamentoPagoDeLocacao() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        var fornecedor = fornecedor("Locadora Central", "11222333000181");
        LocalDate hoje = LocalDate.now();

        LocacaoFerramentaService.LocacaoView locacao = locacaoFerramentaService.criar(
                gestor, obra.getId(), fornecedor.getId(), "Betoneira",
                BigDecimal.ONE, "UN", new BigDecimal("400.00"),
                RecorrenciaLocacao.MENSAL, hoje, hoje.plusDays(10));
        locacaoFerramentaService.enviarParaPagamento(gestor, locacao.id());
        OrdemCompra ordem = ordemService.listarOrdens(gestor, obra.getId()).stream()
                .filter(o -> o.getLocacao() != null
                        && o.getLocacao().getId().equals(locacao.id()))
                .findFirst().orElseThrow();
        Pagamento pagamento = ordemService.aprovar(financeiro, ordem.getId());
        pagamentoService.pagar(financeiro, pagamento.getId());

        pagamentoService.excluir(financeiro, pagamento.getId());

        assertThat(pagamentoService.listar(financeiro, null, null, obra.getId(), null, null)).isEmpty();
        assertThat(gastoService.listar(financeiro, obra.getId(), null, null, null).itens()).isEmpty();
        assertThat(locacaoFerramentaService.listar(gestor, obra.getId())).singleElement()
                .extracting(LocacaoFerramentaService.LocacaoView::status)
                .isEqualTo(StatusLocacao.ENVIADA_PAGAMENTO);
        assertThat(ordemService.buscarOrdem(financeiro, ordem.getId()).getStatus())
                .isEqualTo(StatusOrdem.CRIADA);
    }

    @Test
    @DisplayName("CT-IMP-31 - GESTOR vê a lista de pagamentos sem a chave PIX")
    void pixOcultoParaGestor() {
        Obra obra = obra("Obra A");
        pagamentoDeDiaria(obra);
        Sessao gestor = gestor(obra);

        List<PagamentoService.PagamentoView> lista =
                pagamentoService.listar(gestor, null, null, obra.getId(), null, null);

        assertThat(lista).hasSize(1);
        assertThat(lista.getFirst().chavePix()).isNull();
    }

    @Test
    @DisplayName("CT-IMP-32 - FINANCEIRO vê a chave PIX")
    void pixVisivelParaFinanceiro() {
        Obra obra = obra("Obra A");
        pagamentoDeDiaria(obra);
        Sessao financeiro = financeiro(obra);

        List<PagamentoService.PagamentoView> lista =
                pagamentoService.listar(financeiro, null, null, obra.getId(), null, null);

        assertThat(lista.getFirst().chavePix()).isEqualTo("pix@obra.test");
    }

    @Test
    @DisplayName("CT-IMP-33 - ALMOXARIFADO não acessa pagamentos")
    void almoxarifadoSemAcesso() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);

        assertThatThrownBy(() -> pagamentoService.listar(almox, null, null, obra.getId(), null, null))
                .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    @DisplayName("CT-IMP-34 - gasto tem origem única: o mesmo pagamento não gera dois gastos")
    void gastoComOrigemUnica() {
        Obra obra = obra("Obra A");
        Pagamento pagamento = pagamentoDeDiaria(obra);
        Sessao financeiro = financeiro(obra);
        pagamentoService.pagar(financeiro, pagamento.getId());

        assertThatThrownBy(() ->
            jdbc.update("insert into gasto (obra_id, categoria, descricao, valor, data, origem_tipo, origem_id) "
                    + "values (?, 'DIARIA', 'duplicado', 10, current_date, 'PAGAMENTO', ?)",
                    obra.getId(), pagamento.getId())
        ).isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("CT-IMP-35 - consulta de gastos soma o período e filtra por categoria")
    void consultaGastos() {
        Obra obra = obra("Obra A");
        Sessao financeiro = financeiro(obra);
        Pagamento pagamento = pagamentoDeDiaria(obra);
        pagamentoService.pagar(financeiro, pagamento.getId());

        GastoService.ListaGastos lista =
                gastoService.listar(financeiro, obra.getId(), CategoriaGasto.DIARIA, null, null);

        assertThat(lista.itens()).hasSize(1);
        assertThat(lista.total()).isEqualByComparingTo("150.00");
        assertThat(gastoService.listar(financeiro, obra.getId(), CategoriaGasto.COMPRA, null, null).itens())
                .isEmpty();
    }
}
