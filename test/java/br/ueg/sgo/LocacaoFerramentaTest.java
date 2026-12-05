package br.ueg.sgo;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.exception.RegraNegocioException;
import br.ueg.sgo.model.CategoriaGasto;
import br.ueg.sgo.model.Fornecedor;
import br.ueg.sgo.model.Gasto;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.OrdemCompra;
import br.ueg.sgo.model.OrigemGasto;
import br.ueg.sgo.model.RecorrenciaLocacao;
import br.ueg.sgo.model.StatusLocacao;
import br.ueg.sgo.model.StatusPagamento;
import br.ueg.sgo.model.TipoPagamento;
import br.ueg.sgo.repository.GastoRepository;
import br.ueg.sgo.service.LocacaoFerramentaService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocacaoFerramentaTest extends TesteBase {

    @Autowired
    private GastoRepository gastos;

    @Test
    @DisplayName("CT-IMP-115 - locação de ferramenta é cadastrada com fornecedor e datas")
    void cadastrarLocacao() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Fornecedor fornecedor = fornecedor("Locadora Central", "11222333000181");
        LocalDate inicio = LocalDate.now();
        LocalDate vencimento = inicio.plusDays(30);

        LocacaoFerramentaService.LocacaoView locacao = locacaoFerramentaService.criar(
                gestor, obra.getId(), fornecedor.getId(), "Betoneira 400 L",
                new BigDecimal("1.00"), "UN", new BigDecimal("250.00"),
                RecorrenciaLocacao.MENSAL, inicio, vencimento);

        assertThat(locacao.id()).isNotNull();
        assertThat(locacao.fornecedorNome()).isEqualTo("Locadora Central");
        assertThat(locacao.descricao()).isEqualTo("Betoneira 400 L");
        assertThat(locacao.quantidade()).isEqualByComparingTo("1.00");
        assertThat(locacao.unidade()).isEqualTo("UN");
        assertThat(locacao.valor()).isEqualByComparingTo("250.00");
        assertThat(locacao.recorrencia()).isEqualTo(RecorrenciaLocacao.MENSAL);
        assertThat(locacao.dataInicio()).isEqualTo(inicio);
        assertThat(locacao.dataVencimento()).isEqualTo(vencimento);
        assertThat(locacaoFerramentaService.listar(gestor, obra.getId())).hasSize(1);
    }

    @Test
    @DisplayName("CT-IMP-116 - locação pode ser editada e excluída")
    void editarEExcluirLocacao() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Fornecedor fornecedor = fornecedor("Locadora Central", "11222333000181");
        LocacaoFerramentaService.LocacaoView criada = locacaoFerramentaService.criar(
                gestor, obra.getId(), fornecedor.getId(), "Betoneira",
                new BigDecimal("1.00"), "UN", new BigDecimal("200.00"),
                RecorrenciaLocacao.SEMANAL, LocalDate.now(), LocalDate.now().plusDays(10));

        LocacaoFerramentaService.LocacaoView atualizada = locacaoFerramentaService.atualizar(
                gestor, criada.id(), obra.getId(), fornecedor.getId(), "Betoneira 400 L",
                new BigDecimal("2.50"), "UN", new BigDecimal("350.00"),
                RecorrenciaLocacao.QUINZENAL, LocalDate.now(), LocalDate.now().plusDays(20));

        assertThat(atualizada.descricao()).isEqualTo("Betoneira 400 L");
        assertThat(atualizada.quantidade()).isEqualByComparingTo("2.50");
        assertThat(atualizada.valor()).isEqualByComparingTo("350.00");
        assertThat(atualizada.recorrencia()).isEqualTo(RecorrenciaLocacao.QUINZENAL);

        locacaoFerramentaService.excluir(gestor, criada.id());

        assertThat(locacaoFerramentaService.listar(gestor, obra.getId())).isEmpty();
    }

    @Test
    @DisplayName("CT-IMP-117 - vencimento anterior ao início é recusado")
    void vencimentoAnteriorAoInicio() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Fornecedor fornecedor = fornecedor("Locadora Central", "11222333000181");

        assertThatThrownBy(() -> locacaoFerramentaService.criar(
                gestor, obra.getId(), fornecedor.getId(), "Andaime",
                BigDecimal.ONE, "UN", new BigDecimal("100.00"),
                RecorrenciaLocacao.DIARIA, LocalDate.now(), LocalDate.now().minusDays(1)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("anterior");
    }

    @Test
    @DisplayName("CT-IMP-118 - quantidade deve ser maior que zero")
    void quantidadeInvalida() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Fornecedor fornecedor = fornecedor("Locadora Central", "11222333000181");

        assertThatThrownBy(() -> locacaoFerramentaService.criar(
                gestor, obra.getId(), fornecedor.getId(), "Andaime",
                BigDecimal.ZERO, "UN", new BigDecimal("100.00"),
                RecorrenciaLocacao.DIARIA, LocalDate.now(), LocalDate.now().plusDays(1)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("maior que zero");
    }

    @Test
    @DisplayName("CT-IMP-122 - pagamento gera a próxima locação com o próximo vencimento")
    void pagamentoGeraProximaLocacao() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Fornecedor fornecedor = fornecedor("Locadora Central", "11222333000181");
        LocalDate hoje = LocalDate.now();
        LocalDate vencimento = hoje.plusDays(10);
        LocacaoFerramentaService.LocacaoView locacao = locacaoFerramentaService.criar(
                gestor, obra.getId(), fornecedor.getId(), "Betoneira",
                BigDecimal.ONE, "UN", new BigDecimal("500.00"),
                RecorrenciaLocacao.MENSAL, hoje, vencimento);

        locacaoFerramentaService.atualizarStatus(gestor, locacao.id(), StatusLocacao.PAGO);

        assertThat(locacaoFerramentaService.listar(gestor, obra.getId())).hasSize(2);
        LocacaoFerramentaService.LocacaoView proxima = locacaoFerramentaService
                .listar(gestor, obra.getId()).stream()
                .filter(l -> l.status() == StatusLocacao.PENDENTE)
                .findFirst().orElseThrow();
        assertThat(proxima.dataInicio()).isEqualTo(vencimento);
        assertThat(proxima.dataVencimento()).isEqualTo(vencimento.plusMonths(1));
        assertThat(proxima.valor()).isEqualByComparingTo("500.00");
        assertThat(proxima.recorrencia()).isEqualTo(RecorrenciaLocacao.MENSAL);
    }

    @Test
    @DisplayName("CT-IMP-123 - encerrar locação lança o gasto e interrompe a recorrência")
    void locacaoEncerradaNaoGeraNovosRegistros() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Fornecedor fornecedor = fornecedor("Locadora Central", "11222333000181");
        LocalDate hoje = LocalDate.now();
        LocacaoFerramentaService.LocacaoView locacao = locacaoFerramentaService.criar(
                gestor, obra.getId(), fornecedor.getId(), "Andaime",
                BigDecimal.ONE, "UN", new BigDecimal("150.00"),
                RecorrenciaLocacao.SEMANAL, hoje, hoje.plusDays(7));

        LocacaoFerramentaService.LocacaoView encerrada =
                locacaoFerramentaService.encerrar(gestor, locacao.id());

        assertThat(encerrada.status()).isEqualTo(StatusLocacao.ENCERRADA);
        Gasto gasto = gastos.findFirstByOrigemTipoAndOrigemId(
                OrigemGasto.LOCACAO, locacao.id()).orElseThrow();
        assertThat(gasto.getValor()).isEqualByComparingTo("150.00");
        assertThatThrownBy(() ->
                locacaoFerramentaService.atualizarStatus(gestor, locacao.id(), StatusLocacao.PAGO))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("encerrada");
        assertThat(locacaoFerramentaService.listar(gestor, obra.getId())).hasSize(1);

        LocacaoFerramentaService.LocacaoView reaberta =
                locacaoFerramentaService.reabrir(gestor, locacao.id());
        assertThat(reaberta.status()).isEqualTo(StatusLocacao.PENDENTE);
        assertThat(gastos.findFirstByOrigemTipoAndOrigemId(
                OrigemGasto.LOCACAO, locacao.id())).isEmpty();
    }

    @Test
    @DisplayName("CT-IMP-124 - locação paga cria e atualiza o gasto da obra")
    void statusPagoSincronizaGasto() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Fornecedor fornecedor = fornecedor("Locadora Central", "11222333000181");
        LocalDate hoje = LocalDate.now();
        LocacaoFerramentaService.LocacaoView locacao = locacaoFerramentaService.criar(
                gestor, obra.getId(), fornecedor.getId(), "Betoneira",
                BigDecimal.ONE, "UN", new BigDecimal("250.00"),
                RecorrenciaLocacao.MENSAL, hoje, hoje.plusDays(30));

        locacaoFerramentaService.atualizarStatus(gestor, locacao.id(), StatusLocacao.PAGO);

        Gasto gasto = gastos.findFirstByOrigemTipoAndOrigemId(
                OrigemGasto.LOCACAO, locacao.id()).orElseThrow();
        assertThat(gasto.getValor()).isEqualByComparingTo("250.00");
        assertThat(gasto.getCategoria()).isEqualTo(CategoriaGasto.LOCACAO);
        assertThat(gasto.getObra().getId()).isEqualTo(obra.getId());
        assertThat(gasto.getDescricao()).contains("Betoneira");

        locacaoFerramentaService.atualizar(gestor, locacao.id(), obra.getId(), fornecedor.getId(),
                "Betoneira 400 L", BigDecimal.ONE, "UN", new BigDecimal("320.00"),
                RecorrenciaLocacao.MENSAL, hoje, hoje.plusDays(30));

        Gasto atualizado = gastos.findFirstByOrigemTipoAndOrigemId(
                OrigemGasto.LOCACAO, locacao.id()).orElseThrow();
        assertThat(atualizado.getValor()).isEqualByComparingTo("320.00");
        assertThat(atualizado.getDescricao()).contains("Betoneira 400 L");

        locacaoFerramentaService.atualizarStatus(gestor, locacao.id(), StatusLocacao.PENDENTE);

        assertThat(gastos.findFirstByOrigemTipoAndOrigemId(
                OrigemGasto.LOCACAO, locacao.id())).isEmpty();
    }

    @Test
    @DisplayName("CT-IMP-126 - locação enviada para pagamento passa por solicitação, aprovação e pagamento")
    void fluxoEnviarAprovarPagarLocacao() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Fornecedor fornecedor = fornecedor("Locadora Central", "11222333000181");
        LocalDate hoje = LocalDate.now();
        LocalDate vencimento = hoje.plusDays(10);
        LocacaoFerramentaService.LocacaoView locacao = locacaoFerramentaService.criar(
                gestor, obra.getId(), fornecedor.getId(), "Betoneira",
                BigDecimal.ONE, "UN", new BigDecimal("400.00"),
                RecorrenciaLocacao.MENSAL, hoje, vencimento);

        LocacaoFerramentaService.LocacaoView enviada =
                locacaoFerramentaService.enviarParaPagamento(gestor, locacao.id());

        assertThat(enviada.status()).isEqualTo(StatusLocacao.ENVIADA_PAGAMENTO);
        OrdemCompra ordem = ordemService.listarOrdens(gestor, obra.getId()).stream()
                .filter(o -> o.getLocacao() != null
                        && o.getLocacao().getId().equals(locacao.id()))
                .findFirst().orElseThrow();
        assertThat(ordem.getFornecedor().getId()).isEqualTo(fornecedor.getId());
        assertThat(ordem.getValorTotal()).isEqualByComparingTo("400.00");
        assertThat(ordem.getDescricao()).contains("Betoneira");
        LocacaoFerramentaService.LocacaoView reenvio =
                locacaoFerramentaService.enviarParaPagamento(gestor, locacao.id());
        assertThat(reenvio.status()).isEqualTo(StatusLocacao.ENVIADA_PAGAMENTO);
        assertThat(ordemService.listarOrdens(gestor, obra.getId())).hasSize(1);

        var pagamento = ordemService.aprovar(financeiro, ordem.getId());
        Gasto gasto = pagamentoService.pagar(financeiro, pagamento.getId());

        assertThat(gasto.getCategoria()).isEqualTo(CategoriaGasto.LOCACAO);
        assertThat(gasto.getFornecedorNome()).isEqualTo("Locadora Central");
        assertThat(gasto.getValor()).isEqualByComparingTo("400.00");
        assertThat(locacaoFerramentaService.listar(gestor, obra.getId())).hasSize(2);
        assertThat(locacaoFerramentaService.listar(gestor, obra.getId()).stream()
                .filter(l -> l.status() == StatusLocacao.PAGO)
                .findFirst().orElseThrow().id()).isEqualTo(locacao.id());
        LocacaoFerramentaService.LocacaoView proxima = locacaoFerramentaService
                .listar(gestor, obra.getId()).stream()
                .filter(l -> l.status() == StatusLocacao.PENDENTE)
                .findFirst().orElseThrow();
        assertThat(proxima.dataVencimento()).isEqualTo(vencimento.plusMonths(1));
    }

    @Test
    @DisplayName("CT-IMP-128 - almoxarifado aprova a solicitação gerada pela locação")
    void almoxarifadoAprovaSolicitacaoDaLocacao() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Sessao almoxarifado = almoxarifado(obra);
        Fornecedor fornecedor = fornecedor("Locadora Central", "11222333000181");
        LocalDate hoje = LocalDate.now();
        LocacaoFerramentaService.LocacaoView locacao = locacaoFerramentaService.criar(
                gestor, obra.getId(), fornecedor.getId(), "Betoneira",
                BigDecimal.ONE, "UN", new BigDecimal("300.00"),
                RecorrenciaLocacao.MENSAL, hoje, hoje.plusDays(30));
        locacaoFerramentaService.enviarParaPagamento(gestor, locacao.id());
        OrdemCompra ordem = ordemService.listarOrdens(gestor, obra.getId()).stream()
                .filter(o -> o.getLocacao() != null
                        && o.getLocacao().getId().equals(locacao.id()))
                .findFirst().orElseThrow();

        var pagamento = ordemService.aprovar(almoxarifado, ordem.getId());

        assertThat(pagamento.getStatus()).isEqualTo(StatusPagamento.PENDENTE);
        assertThat(pagamento.getValor()).isEqualByComparingTo("300.00");
        assertThat(pagamentoService.listar(financeiro(obra), TipoPagamento.ORDEM_COMPRA,
                StatusPagamento.PENDENTE, obra.getId(), null, null))
                .singleElement()
                .satisfies(v -> assertThat(v.podePagar()).isTrue());
    }

    @Test
    @DisplayName("CT-IMP-127 - cancelar a solicitação devolve a locação para pendente")
    void cancelarSolicitacaoDevolveLocacao() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Fornecedor fornecedor = fornecedor("Locadora Central", "11222333000181");
        LocalDate hoje = LocalDate.now();
        LocacaoFerramentaService.LocacaoView locacao = locacaoFerramentaService.criar(
                gestor, obra.getId(), fornecedor.getId(), "Andaime",
                BigDecimal.ONE, "UN", new BigDecimal("200.00"),
                RecorrenciaLocacao.SEMANAL, hoje, hoje.plusDays(7));
        locacaoFerramentaService.enviarParaPagamento(gestor, locacao.id());
        OrdemCompra ordem = ordemService.listarOrdens(gestor, obra.getId()).stream()
                .filter(o -> o.getLocacao() != null
                        && o.getLocacao().getId().equals(locacao.id()))
                .findFirst().orElseThrow();

        ordemService.cancelar(gestor, ordem.getId());

        assertThat(locacaoFerramentaService.listar(gestor, obra.getId())).singleElement()
                .extracting(LocacaoFerramentaService.LocacaoView::status)
                .isEqualTo(StatusLocacao.PENDENTE);

        locacaoFerramentaService.excluir(gestor, locacao.id());
        assertThat(locacaoFerramentaService.listar(gestor, obra.getId())).isEmpty();
    }

    @Test
    @DisplayName("CT-IMP-125 - excluir locação paga remove o gasto correspondente")
    void excluirLocacaoPagaRemoveGasto() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Fornecedor fornecedor = fornecedor("Locadora Central", "11222333000181");
        LocalDate hoje = LocalDate.now();
        LocacaoFerramentaService.LocacaoView locacao = locacaoFerramentaService.criar(
                gestor, obra.getId(), fornecedor.getId(), "Andaime",
                BigDecimal.ONE, "UN", new BigDecimal("150.00"),
                RecorrenciaLocacao.SEMANAL, hoje, hoje.plusDays(7));
        locacaoFerramentaService.atualizarStatus(gestor, locacao.id(), StatusLocacao.PAGO);

        locacaoFerramentaService.excluir(gestor, locacao.id());

        assertThat(gastos.findFirstByOrigemTipoAndOrigemId(
                OrigemGasto.LOCACAO, locacao.id())).isEmpty();
    }

    @Test
    @DisplayName("CT-IMP-121 - recorrência do vencimento é obrigatória")
    void recorrenciaObrigatoria() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Fornecedor fornecedor = fornecedor("Locadora Central", "11222333000181");

        assertThatThrownBy(() -> locacaoFerramentaService.criar(
                gestor, obra.getId(), fornecedor.getId(), "Andaime",
                BigDecimal.ONE, "UN", new BigDecimal("100.00"),
                null, LocalDate.now(), LocalDate.now().plusDays(1)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("recorrência");
    }

    @Test
    @DisplayName("CT-IMP-119 - locação exige fornecedor cadastrado")
    void fornecedorInexistente() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);

        assertThatThrownBy(() -> locacaoFerramentaService.criar(
                gestor, obra.getId(), 999L, "Andaime",
                BigDecimal.ONE, "UN", new BigDecimal("100.00"),
                RecorrenciaLocacao.DIARIA, LocalDate.now(), LocalDate.now().plusDays(1)))
                .isInstanceOf(NaoEncontradoException.class)
                .hasMessageContaining("fornecedor");
    }
}
