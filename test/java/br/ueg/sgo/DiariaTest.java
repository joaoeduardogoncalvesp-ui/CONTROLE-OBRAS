package br.ueg.sgo;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Diaria;
import br.ueg.sgo.model.Funcionario;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Pagamento;
import br.ueg.sgo.model.StatusDiaria;
import br.ueg.sgo.model.StatusPagamento;
import br.ueg.sgo.model.StatusUsuario;
import br.ueg.sgo.repository.AuditoriaRepository;
import br.ueg.sgo.exception.AcessoNegadoException;
import br.ueg.sgo.service.DiariaService;
import br.ueg.sgo.service.GastoService;
import br.ueg.sgo.service.PagamentoService;
import br.ueg.sgo.exception.RegraNegocioException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DiariaTest extends TesteBase {

    @Autowired
    private AuditoriaRepository auditorias;

    private final LocalDate ontem = LocalDate.now().minusDays(1);

    @Test
    @DisplayName("CT-IMP-13 - lançamento usa o valor padrão do funcionário")
    void lancarComValorPadrao() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao gestor = gestor(obra);

        DiariaService.ResultadoLancamento resultado =
                diariaService.lancar(gestor, funcionario.getId(), ontem, null, BigDecimal.ZERO, "ok");

        assertThat(resultado.diaria().getValor()).isEqualByComparingTo("150.00");
        assertThat(resultado.diaria().getStatus()).isEqualTo(StatusDiaria.ABERTA);
        assertThat(resultado.avisoDuplicidade()).isFalse();
    }

    @Test
    @DisplayName("CT-IMP-13A - lançamento para todos usa os ativos e ignora duplicadas")
    void lancarParaTodos() {
        Obra obra = obra("Obra A");
        Funcionario primeiro = funcionario(obra);
        Funcionario segundo = funcionario(obra, "11122233344");
        Funcionario inativo = funcionario(obra, "22233344455");
        inativo.setStatus(StatusUsuario.INATIVO);
        funcionarios.save(inativo);
        Sessao gestor = gestor(obra);

        diariaService.lancar(gestor, primeiro.getId(), ontem, null, null, null);

        DiariaService.ResultadoLancamentoTodos resultado = diariaService.lancarParaTodos(
                gestor, obra.getId(), ontem, null, BigDecimal.ZERO, "equipe");

        assertThat(resultado.diarias()).hasSize(1);
        assertThat(resultado.diarias().getFirst().getFuncionario().getId()).isEqualTo(segundo.getId());
        assertThat(resultado.duplicadas()).isEqualTo(1);
        assertThat(resultado.semValor()).isZero();
        assertThat(diariaService.abertasPorObra(gestor, obra.getId())).hasSize(2);
    }

    @Test
    @DisplayName("CT-IMP-14 - data futura é recusada (D08)")
    void dataFutura() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao gestor = gestor(obra);

        assertThatThrownBy(() -> diariaService.lancar(gestor, funcionario.getId(),
                LocalDate.now().plusDays(1), null, null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("não pode ser futura");
    }

    @Test
    @DisplayName("CT-IMP-15 - funcionário inativo não recebe diária")
    void funcionarioInativo() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        funcionario.setStatus(StatusUsuario.INATIVO);
        funcionarios.save(funcionario);
        Sessao gestor = gestor(obra);

        assertThatThrownBy(() -> diariaService.lancar(gestor, funcionario.getId(), ontem, null, null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("inativo");
    }

    @Test
    @DisplayName("CT-IMP-16 - diária repetida no mesmo dia gera aviso, não bloqueio")
    void avisoDuplicidade() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao gestor = gestor(obra);

        diariaService.lancar(gestor, funcionario.getId(), ontem, null, null, null);
        DiariaService.ResultadoLancamento segundo =
                diariaService.lancar(gestor, funcionario.getId(), ontem, null, null, null);

        assertThat(segundo.avisoDuplicidade()).isTrue();
        assertThat(segundo.diaria().getId()).isNotNull();
    }

    @Test
    @DisplayName("CT-IMP-17 - ALMOXARIFADO não lança diária")
    void perfilSemPermissao() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao almox = almoxarifado(obra);

        assertThatThrownBy(() -> diariaService.lancar(almox, funcionario.getId(), ontem, null, null, null))
                .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    @DisplayName("CT-IMP-18 - fechamento soma valor + adicional e gera pagamento pendente")
    void fecharGeraPagamento() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);

        diariaService.lancar(gestor, funcionario.getId(), ontem, new BigDecimal("150.00"),
                new BigDecimal("25.50"), null);
        diariaService.lancar(gestor, funcionario.getId(), ontem.plusDays(0), null, null, null);

        Pagamento pagamento = diariaService.fechar(financeiro, funcionario.getId(), ontem, ontem);

        assertThat(pagamento.getStatus()).isEqualTo(StatusPagamento.PENDENTE);
        assertThat(pagamento.getValor()).isEqualByComparingTo("325.50");
        assertThat(pagamento.getPeriodoInicio()).isEqualTo(ontem);
        assertThat(diariaService.abertas(gestor, funcionario.getId())).isEmpty();
    }

    @Test
    @DisplayName("CT-IMP-18A - fechamento total gera um pagamento por funcionário")
    void fecharTodosGeraPagamentoPorFuncionario() {
        Obra obra = obra("Obra A");
        Funcionario primeiro = funcionario(obra);
        Funcionario segundo = funcionario(obra, "11122233344");
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);

        diariaService.lancar(gestor, primeiro.getId(), ontem, new BigDecimal("150.00"),
                new BigDecimal("25.50"), null);
        diariaService.lancar(gestor, segundo.getId(), ontem.minusDays(1), new BigDecimal("200.00"),
                BigDecimal.ZERO, null);

        List<Pagamento> pagamentos = diariaService.fecharTodos(
                financeiro, obra.getId(), ontem.minusDays(2), ontem);

        assertThat(pagamentos).hasSize(2);
        assertThat(pagamentos).extracting(p -> p.getValor().doubleValue())
                .containsExactlyInAnyOrder(175.50, 200.00);
        assertThat(pagamentos).allMatch(p -> p.getStatus() == StatusPagamento.PENDENTE);
        assertThat(diariaService.abertasPorObra(gestor, obra.getId())).isEmpty();
    }

    @Test
    @DisplayName("CT-IMP-18B - fechamento total sem diárias abertas falha")
    void fecharTodosSemDiarias() {
        Obra obra = obra("Obra A");
        Sessao financeiro = financeiro(obra);

        assertThatThrownBy(() -> diariaService.fecharTodos(financeiro, obra.getId(), ontem, ontem))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("não há diárias abertas");
    }

    @Test
    @DisplayName("CT-IMP-19 - fechamento sem diárias abertas falha")
    void fecharSemDiarias() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao financeiro = financeiro(obra);

        assertThatThrownBy(() -> diariaService.fechar(financeiro, funcionario.getId(), ontem, ontem))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("não há diárias abertas");
    }

    @Test
    @DisplayName("CT-IMP-20 - período invertido é recusado")
    void periodoInvertido() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao financeiro = financeiro(obra);

        assertThatThrownBy(() -> diariaService.fechar(financeiro, funcionario.getId(), ontem, ontem.minusDays(2)))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("anterior");
    }

    @Test
    @DisplayName("CT-IMP-21 - GESTOR não fecha diárias")
    void gestorNaoFecha() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao gestor = gestor(obra);

        assertThatThrownBy(() -> diariaService.fechar(gestor, funcionario.getId(), ontem, ontem))
                .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    @DisplayName("CT-IMP-22 - ADMIN reabre diárias pendentes")
    void reabrirDevolveParaAberta() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Sessao admin = admin();

        diariaService.lancar(gestor, funcionario.getId(), ontem, null, null, null);
        Pagamento pagamento = diariaService.fechar(financeiro, funcionario.getId(), ontem, ontem);

        diariaService.reabrir(admin, pagamento.getId());

        List<Diaria> abertas = diariaService.abertas(gestor, funcionario.getId());
        assertThat(abertas).hasSize(1);
        assertThat(abertas.getFirst().getPagamento()).isNull();
        assertThat(pagamentoService.listar(admin, null, null, obra.getId(), null, null)).isEmpty();
    }

    @Test
    @DisplayName("CT-IMP-23 - FINANCEIRO não reabre diárias")
    void financeiroNaoReabre() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);

        diariaService.lancar(gestor, funcionario.getId(), ontem, null, null, null);
        Pagamento pagamento = diariaService.fechar(financeiro, funcionario.getId(), ontem, ontem);

        assertThatThrownBy(() -> diariaService.reabrir(financeiro, pagamento.getId()))
                .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    @DisplayName("CT-IMP-24 - diárias pagas não podem ser reabertas")
    void pagoNaoReabre() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Sessao admin = admin();

        diariaService.lancar(gestor, funcionario.getId(), ontem, null, null, null);
        Pagamento pagamento = diariaService.fechar(financeiro, funcionario.getId(), ontem, ontem);
        pagamentoService.pagar(financeiro, pagamento.getId());

        assertThatThrownBy(() -> diariaService.reabrir(admin, pagamento.getId()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("já pagas");
    }

    @Test
    @DisplayName("CT-IMP-25 - ADMIN edita diária aberta e a alteração é auditada")
    void editarDiariaAbertaComAuditoria() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao gestor = gestor(obra);
        Sessao admin = admin();

        Diaria diaria = diariaService.lancar(gestor, funcionario.getId(), ontem, null, null, null).diaria();

        Diaria editada = diariaService.editar(admin, diaria.getId(), new BigDecimal("200.00"), null, "corrigido");

        assertThat(editada.getValor()).isEqualByComparingTo("200.00");
        assertThat(editada.getObservacao()).isEqualTo("corrigido");
        assertThat(auditorias.findByEntidadeAndEntidadeId("DIARIA", diaria.getId()))
                .anyMatch(a -> a.getCampo().equals("valor")
                        && "150.00".equals(a.getValorAntes())
                        && "200.00".equals(a.getValorDepois()));
    }

    @Test
    @DisplayName("CT-IMP-25A - lista todas as diárias abertas da obra")
    void listarTodasDiariasAbertasDaObra() {
        Obra obra = obra("Obra A");
        Obra outra = obra("Obra B");
        Funcionario primeiro = funcionario(obra);
        Funcionario segundo = funcionario(obra, "11122233344");
        Funcionario deOutraObra = funcionario(outra, "22233344455");
        Sessao admin = admin();

        diariaService.lancar(gestor(obra), primeiro.getId(), ontem, null, null, null);
        diariaService.lancar(gestor(obra), segundo.getId(), ontem.minusDays(1), null, null, null);
        diariaService.lancar(gestor(outra), deOutraObra.getId(), ontem, null, null, null);

        assertThat(diariaService.abertasPorObra(admin, obra.getId()))
                .extracting(d -> d.getFuncionario().getId())
                .containsExactly(primeiro.getId(), segundo.getId());
    }

    @Test
    @DisplayName("CT-IMP-25B - ADMIN edita todos os campos da diária aberta")
    void editarTodosCamposDiariaAberta() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Funcionario outro = funcionario(obra, "11122233344");
        Sessao gestor = gestor(obra);
        Sessao admin = admin();

        LocalDate dataOriginal = ontem.minusDays(2);
        LocalDate novaData = ontem.minusDays(1);
        Diaria diaria = diariaService.lancar(gestor, funcionario.getId(), dataOriginal, null, null, null).diaria();

        Diaria editada = diariaService.editar(admin, diaria.getId(), outro.getId(), novaData,
                new BigDecimal("200.00"), new BigDecimal("25.00"), "corrigida");

        assertThat(editada.getFuncionario().getId()).isEqualTo(outro.getId());
        assertThat(editada.getData()).isEqualTo(novaData);
        assertThat(editada.getValor()).isEqualByComparingTo("200.00");
        assertThat(editada.getAdicional()).isEqualByComparingTo("25.00");
        assertThat(editada.getObservacao()).isEqualTo("corrigida");
        assertThat(auditorias.findByEntidadeAndEntidadeId("DIARIA", diaria.getId()))
                .extracting(a -> a.getCampo())
                .contains("funcionario", "data", "valor", "adicional", "observacao");
    }

    @Test
    @DisplayName("CT-IMP-26 - diária fechada não pode ser editada")
    void editarDiariaFechada() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Sessao admin = admin();

        Diaria diaria = diariaService.lancar(gestor, funcionario.getId(), ontem, null, null, null).diaria();
        diariaService.fechar(financeiro, funcionario.getId(), ontem, ontem);

        assertThatThrownBy(() -> diariaService.editar(admin, diaria.getId(), new BigDecimal("10.00"), null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("aberta");
    }

    @Test
    @DisplayName("CT-IMP-27A - histórico por obra traz diárias fechadas de todos os funcionários")
    void historicoPorObraIncluiFechadas() {
        Obra obra = obra("Obra A");
        Funcionario primeiro = funcionario(obra);
        Funcionario segundo = funcionario(obra, "11122233344");
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);

        diariaService.lancar(gestor, primeiro.getId(), ontem, null, null, null);
        diariaService.lancar(gestor, segundo.getId(), ontem.minusDays(1), null, null, null);
        List<Pagamento> pagamentos = diariaService.fecharTodos(
                financeiro, obra.getId(), ontem.minusDays(2), ontem);

        assertThat(diariaService.historicoPorObra(gestor, obra.getId(),
                ontem.minusDays(2), ontem))
                .hasSize(2)
                .allMatch(d -> d.getStatus() == StatusDiaria.FECHADA);

        for (Pagamento pagamento : pagamentos) {
            pagamentoService.pagar(financeiro, pagamento.getId());
        }

        assertThat(diariaService.historicoPorObra(gestor, obra.getId(),
                ontem.minusDays(2), ontem))
                .hasSize(2)
                .allMatch(d -> d.getStatus() == StatusDiaria.PAGA);
        assertThat(diariaService.historicoPorObra(gestor, obra.getId(), ontem, ontem)).hasSize(1);
    }

    @Test
    @DisplayName("CT-IMP-27 - histórico traz diárias fechadas, pagas ou não")
    void historicoIncluiFechadasEPagas() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);

        diariaService.lancar(gestor, funcionario.getId(), ontem.minusDays(1), null, null, null);
        diariaService.lancar(gestor, funcionario.getId(), ontem, null, null, null);
        Pagamento pagamento = diariaService.fechar(financeiro, funcionario.getId(),
                ontem.minusDays(1), ontem);

        List<Diaria> fechadas = diariaService.historico(gestor, funcionario.getId(),
                ontem.minusDays(1), ontem);
        assertThat(fechadas).hasSize(2)
                .allMatch(d -> d.getStatus() == StatusDiaria.FECHADA);
        assertThat(fechadas.getFirst().getPeriodoInicio()).isEqualTo(ontem.minusDays(1));
        assertThat(fechadas.getFirst().getPeriodoFim()).isEqualTo(ontem);

        pagamentoService.pagar(financeiro, pagamento.getId());

        assertThat(diariaService.historico(gestor, funcionario.getId(),
                ontem.minusDays(1), ontem))
                .hasSize(2)
                .allMatch(d -> d.getStatus() == StatusDiaria.PAGA);
        assertThat(diariaService.historico(gestor, funcionario.getId(),
                ontem.minusDays(5), ontem.minusDays(3))).isEmpty();
    }

    @Test
    @DisplayName("CT-IMP-27B - ADMIN exclui diária aberta e audita")
    void excluirDiariaAberta() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao gestor = gestor(obra);
        Sessao admin = admin();

        Diaria diaria = diariaService.lancar(gestor, funcionario.getId(), ontem, null, null, null).diaria();

        diariaService.excluir(admin, diaria.getId());

        assertThat(diariaService.abertas(gestor, funcionario.getId())).isEmpty();
        assertThat(auditorias.findByEntidadeAndEntidadeId("DIARIA", diaria.getId()))
                .anyMatch(a -> a.getCampo().equals("exclusao"));
    }

    @Test
    @DisplayName("CT-IMP-27C - exclusão de diária fechada recalcula o pagamento pendente")
    void excluirDiariaFechadaRecalculaPagamento() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Sessao admin = admin();

        diariaService.lancar(gestor, funcionario.getId(), ontem.minusDays(1),
                new BigDecimal("100.00"), BigDecimal.ZERO, null);
        diariaService.lancar(gestor, funcionario.getId(), ontem,
                new BigDecimal("150.00"), new BigDecimal("25.50"), null);
        Pagamento pagamento = diariaService.fechar(financeiro, funcionario.getId(),
                ontem.minusDays(1), ontem);

        Diaria primeira = diariaService.historico(admin, funcionario.getId(),
                ontem.minusDays(1), ontem).getFirst();
        diariaService.excluir(admin, primeira.getId());

        PagamentoService.PagamentoView restante = pagamentoService
                .listar(admin, null, null, obra.getId(), null, null)
                .stream()
                .filter(p -> p.id().equals(pagamento.getId()))
                .findFirst()
                .orElseThrow();
        assertThat(restante.valor()).isEqualByComparingTo("175.50");
        assertThat(restante.periodoInicio()).isEqualTo(ontem);
        assertThat(restante.periodoFim()).isEqualTo(ontem);
    }

    @Test
    @DisplayName("CT-IMP-27D - exclusão da última diária paga remove pagamento e gasto")
    void excluirUltimaDiariaPagaRemovePagamentoEGasto() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Sessao admin = admin();

        diariaService.lancar(gestor, funcionario.getId(), ontem, null, null, null);
        Pagamento pagamento = diariaService.fechar(financeiro, funcionario.getId(), ontem, ontem);
        pagamentoService.pagar(financeiro, pagamento.getId());
        Diaria paga = diariaService.historico(admin, funcionario.getId(), ontem, ontem).getFirst();

        diariaService.excluir(admin, paga.getId());

        assertThat(diariaService.historico(admin, funcionario.getId(), ontem, ontem)).isEmpty();
        assertThat(pagamentoService.listar(admin, null, null, obra.getId(), null, null)).isEmpty();
        assertThat(gastoService.listar(admin, obra.getId(), null, null, null).itens()).isEmpty();
    }

    @Test
    @DisplayName("CT-IMP-27E - exclusão de diária paga recalcula pagamento e gasto")
    void excluirDiariaPagaAjustaPagamentoEGasto() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Sessao admin = admin();

        diariaService.lancar(gestor, funcionario.getId(), ontem.minusDays(1),
                new BigDecimal("100.00"), BigDecimal.ZERO, null);
        diariaService.lancar(gestor, funcionario.getId(), ontem,
                new BigDecimal("150.00"), new BigDecimal("25.50"), null);
        Pagamento pagamento = diariaService.fechar(financeiro, funcionario.getId(),
                ontem.minusDays(1), ontem);
        pagamentoService.pagar(financeiro, pagamento.getId());

        Diaria primeira = diariaService.historico(admin, funcionario.getId(),
                ontem.minusDays(1), ontem).getFirst();
        diariaService.excluir(admin, primeira.getId());

        PagamentoService.PagamentoView restante = pagamentoService
                .listar(admin, null, null, obra.getId(), null, null)
                .stream()
                .filter(p -> p.id().equals(pagamento.getId()))
                .findFirst()
                .orElseThrow();
        assertThat(restante.valor()).isEqualByComparingTo("175.50");
        assertThat(restante.periodoInicio()).isEqualTo(ontem);
        assertThat(restante.periodoFim()).isEqualTo(ontem);

        GastoService.ListaGastos gastos = gastoService.listar(admin, obra.getId(), null, null, null);
        assertThat(gastos.itens()).hasSize(1);
        assertThat(gastos.itens().getFirst().getValor()).isEqualByComparingTo("175.50");
        assertThat(gastos.total()).isEqualByComparingTo("175.50");
    }
}
