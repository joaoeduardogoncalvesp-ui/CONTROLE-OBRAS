package br.ueg.sgo;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Prestacao;
import br.ueg.sgo.model.PrestacaoLancamento;
import br.ueg.sgo.model.CategoriaDespesa;
import br.ueg.sgo.model.CategoriaGasto;
import br.ueg.sgo.model.StatusPrestacao;
import br.ueg.sgo.service.CategoriaDespesaService;
import br.ueg.sgo.service.PrestacaoService;
import br.ueg.sgo.exception.RegraNegocioException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PrestacaoTest extends TesteBase {

    private final LocalDate ontem = LocalDate.now().minusDays(1);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CategoriaDespesaService categoriaDespesaService;

    private Prestacao novaPrestacao(Sessao sessao, Obra obra, String recebido) {
        return prestacaoService.abrir(sessao, obra.getId(), "Prestação " + obra.getNome(),
                LocalDate.now(), new BigDecimal(recebido));
    }

    @Test
    @DisplayName("CT-IMP-135 - anexo do lançamento pode ser removido")
    void removerAnexoLancamento() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Prestacao prestacao = prestacaoService.abrir(gestor, obra.getId(), "Prestação teste",
                LocalDate.now(), new BigDecimal("1000.00"));
        prestacaoService.lancar(gestor, prestacao.getId(), "Material", LocalDate.now().minusDays(1),
                new BigDecimal("150.00"), CategoriaDespesa.MATERIAL, null, null);
        prestacaoService.anexar(gestor, prestacao.getId(), 1, "/anexos/cupom.jpg", "image/jpeg", 10L);

        PrestacaoLancamento lancamento = prestacaoService.removerAnexo(gestor, prestacao.getId(), 1);

        assertThat(lancamento.getAnexoCaminho()).isNull();
        assertThat(prestacaoService.buscarLancamento(gestor, prestacao.getId(), 1).getAnexoCaminho())
                .isNull();
    }

    @Test
    @DisplayName("CT-IMP-49 - abertura de prestação nasce ABERTA")
    void abrirPrestacao() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);

        Prestacao prestacao = novaPrestacao(gestor, obra, "1000.00");

        assertThat(prestacao.getStatus()).isEqualTo(StatusPrestacao.ABERTA);
        assertThat(prestacao.getValorRecebido()).isEqualByComparingTo("1000.00");
    }

    @Test
    @DisplayName("CT-IMP-50 - lançamentos são numerados sequencialmente")
    void numeracaoDeLancamentos() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Prestacao prestacao = novaPrestacao(gestor, obra, "1000.00");

        PrestacaoLancamento primeiro = prestacaoService.lancar(gestor, prestacao.getId(), "Cimento",
                ontem, new BigDecimal("200.00"), CategoriaDespesa.MATERIAL, null, null);
        PrestacaoLancamento segundo = prestacaoService.lancar(gestor, prestacao.getId(), "Almoço",
                ontem, new BigDecimal("80.00"), CategoriaDespesa.ALIMENTACAO, null, null);

        assertThat(primeiro.getNumero()).isEqualTo(1);
        assertThat(segundo.getNumero()).isEqualTo(2);
    }

    @Test
    @DisplayName("CT-IMP-51 - exclusão renumera os lançamentos restantes (1..n)")
    void exclusaoRenumera() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Prestacao prestacao = novaPrestacao(gestor, obra, "1000.00");

        prestacaoService.lancar(gestor, prestacao.getId(), "Um", ontem, new BigDecimal("10.00"),
                CategoriaDespesa.OUTRO, null, null);
        prestacaoService.lancar(gestor, prestacao.getId(), "Dois", ontem, new BigDecimal("20.00"),
                CategoriaDespesa.OUTRO, null, null);
        prestacaoService.lancar(gestor, prestacao.getId(), "Três", ontem, new BigDecimal("30.00"),
                CategoriaDespesa.OUTRO, null, null);

        prestacaoService.excluir(gestor, prestacao.getId(), 2);

        assertThat(jdbcTemplate.queryForList(
                "select numero from prestacao_lancamento where prestacao_id = ? order by numero",
                Integer.class, prestacao.getId()))
                .containsExactly(1, 2);
        assertThat(jdbcTemplate.queryForList(
                "select descricao from prestacao_lancamento where prestacao_id = ? order by numero",
                String.class, prestacao.getId()))
                .containsExactly("Um", "Três");
    }

    @Test
    @DisplayName("CT-IMP-52 - saldo positivo recebe o rótulo de crédito")
    void saldoPositivo() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Prestacao prestacao = novaPrestacao(gestor, obra, "1000.00");
        prestacaoService.lancar(gestor, prestacao.getId(), "Material", ontem,
                new BigDecimal("400.00"), CategoriaDespesa.MATERIAL, null, null);

        PrestacaoService.Resumo resumo = prestacaoService.resumo(gestor, prestacao.getId());

        assertThat(resumo.saldo()).isEqualByComparingTo("600.00");
        assertThat(resumo.rotuloSaldo()).isEqualTo("SALDO DE CRÉDITO");
    }

    @Test
    @DisplayName("CT-IMP-53 - saldo negativo recebe o rótulo de reembolso")
    void saldoNegativo() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Prestacao prestacao = novaPrestacao(gestor, obra, "100.00");
        prestacaoService.lancar(gestor, prestacao.getId(), "Material", ontem,
                new BigDecimal("400.00"), CategoriaDespesa.MATERIAL, null, null);

        PrestacaoService.Resumo resumo = prestacaoService.resumo(gestor, prestacao.getId());

        assertThat(resumo.saldo()).isEqualByComparingTo("-300.00");
        assertThat(resumo.rotuloSaldo()).isEqualTo("SALDO A REEMBOLSAR");
    }

    @Test
    @DisplayName("CT-IMP-54 - saldo zerado não gera crédito nem reembolso")
    void saldoZerado() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Prestacao prestacao = novaPrestacao(gestor, obra, "400.00");
        prestacaoService.lancar(gestor, prestacao.getId(), "Material", ontem,
                new BigDecimal("400.00"), CategoriaDespesa.MATERIAL, null, null);

        assertThat(prestacaoService.resumo(gestor, prestacao.getId()).rotuloSaldo()).isEqualTo("SEM SALDO");
    }

    @Test
    @DisplayName("CT-IMP-55 - fechar prestação gera um gasto por despesa")
    void fecharGeraGastos() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Prestacao prestacao = novaPrestacao(gestor, obra, "1000.00");

        prestacaoService.lancar(gestor, prestacao.getId(), "Material", ontem,
                new BigDecimal("400.00"), CategoriaDespesa.MATERIAL, null, null);
        prestacaoService.lancar(gestor, prestacao.getId(), "Transporte", ontem,
                new BigDecimal("100.00"), CategoriaDespesa.TRANSPORTE, null, null);

        PrestacaoService.Resumo resumo = prestacaoService.fechar(financeiro, prestacao.getId());

        assertThat(resumo.saldo()).isEqualByComparingTo("500.00");
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from gasto where obra_id = ?", Integer.class, obra.getId())).isEqualTo(2);
        assertThat(gastoService.listar(financeiro, obra.getId(), CategoriaGasto.MATERIAL, null, null).total())
                .isEqualByComparingTo("400.00");
    }

    @Test
    @DisplayName("CT-IMP-147 - prestação pode ser excluída junto com lançamentos e gastos gerados")
    void excluirPrestacao() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Prestacao prestacao = novaPrestacao(gestor, obra, "1000.00");
        prestacaoService.lancar(gestor, prestacao.getId(), "Material", ontem,
                new BigDecimal("400.00"), CategoriaDespesa.MATERIAL, null, null);
        prestacaoService.lancar(gestor, prestacao.getId(), "Transporte", ontem,
                new BigDecimal("100.00"), CategoriaDespesa.TRANSPORTE, null, null);
        prestacaoService.fechar(financeiro, prestacao.getId());

        prestacaoService.excluirPrestacao(gestor, prestacao.getId());

        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from prestacao where id = ?", Integer.class, prestacao.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from prestacao_lancamento where prestacao_id = ?",
                Integer.class, prestacao.getId())).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from gasto where obra_id = ?", Integer.class, obra.getId())).isZero();
        assertThatThrownBy(() -> prestacaoService.buscar(gestor, prestacao.getId()))
                .hasMessageContaining("não encontrada");
    }

    @Test
    @DisplayName("CT-IMP-99 - prestação fechada pode ser reaberta e remove os gastos gerados")
    void reabrirPrestacao() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Prestacao prestacao = novaPrestacao(gestor, obra, "1000.00");
        prestacaoService.lancar(gestor, prestacao.getId(), "Material", ontem,
                new BigDecimal("400.00"), CategoriaDespesa.MATERIAL, null, null);
        prestacaoService.fechar(financeiro, prestacao.getId());

        Prestacao reaberta = prestacaoService.reabrir(financeiro, prestacao.getId());

        assertThat(reaberta.getStatus()).isEqualTo(StatusPrestacao.ABERTA);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from gasto where obra_id = ?", Integer.class, obra.getId())).isZero();
    }

    @Test
    @DisplayName("CT-IMP-106 - prestação reaberta permite salvar os dados editados")
    void atualizarPrestacaoReaberta() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Prestacao prestacao = novaPrestacao(gestor, obra, "1000.00");
        prestacaoService.fechar(financeiro, prestacao.getId());
        prestacaoService.reabrir(financeiro, prestacao.getId());

        Prestacao atualizada = prestacaoService.atualizar(gestor, prestacao.getId(),
                "Prestação revisada", ontem, new BigDecimal("1500.00"));

        assertThat(atualizada.getTitulo()).isEqualTo("Prestação revisada");
        assertThat(atualizada.getDataAbertura()).isEqualTo(ontem);
        assertThat(atualizada.getValorRecebido()).isEqualByComparingTo("1500.00");
    }

    @Test
    @DisplayName("CT-IMP-107 - prestação fechada não permite salvar dados")
    void atualizarPrestacaoFechada() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Prestacao prestacao = novaPrestacao(gestor, obra, "1000.00");
        prestacaoService.fechar(financeiro, prestacao.getId());

        assertThatThrownBy(() -> prestacaoService.atualizar(gestor, prestacao.getId(),
                "Prestação revisada", ontem, new BigDecimal("1500.00")))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("fechada");
    }

    @Test
    @DisplayName("CT-IMP-108 - lançamento de prestação aberta pode ser editado")
    void editarLancamento() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Prestacao prestacao = novaPrestacao(gestor, obra, "1000.00");
        prestacaoService.lancar(gestor, prestacao.getId(), "Cimento", ontem,
                new BigDecimal("200.00"), CategoriaDespesa.MATERIAL, null, null);

        PrestacaoLancamento atualizado = prestacaoService.atualizarLancamento(gestor,
                prestacao.getId(), 1, "Cimento CP-II", ontem.minusDays(1),
                new BigDecimal("250.00"), CategoriaDespesa.OUTRO, "Obra");

        assertThat(atualizado.getDescricao()).isEqualTo("Cimento CP-II");
        assertThat(atualizado.getData()).isEqualTo(ontem.minusDays(1));
        assertThat(atualizado.getValor()).isEqualByComparingTo("250.00");
        assertThat(atualizado.getCategoria()).isEqualTo(CategoriaDespesa.OUTRO);
        assertThat(atualizado.getCategoriaNome()).isEqualTo("Obra");
    }

    @Test
    @DisplayName("CT-IMP-109 - prestação fechada não permite editar lançamento")
    void editarLancamentoFechada() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Prestacao prestacao = novaPrestacao(gestor, obra, "1000.00");
        prestacaoService.lancar(gestor, prestacao.getId(), "Cimento", ontem,
                new BigDecimal("200.00"), CategoriaDespesa.MATERIAL, null, null);
        prestacaoService.fechar(financeiro, prestacao.getId());

        assertThatThrownBy(() -> prestacaoService.atualizarLancamento(gestor,
                prestacao.getId(), 1, "Cimento CP-II", ontem,
                new BigDecimal("250.00"), CategoriaDespesa.MATERIAL, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("fechada");
    }

    @Test
    @DisplayName("CT-IMP-100 - valor recebido é opcional na abertura")
    void valorRecebidoOpcional() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);

        Prestacao prestacao = prestacaoService.abrir(gestor, obra.getId(),
                "Sem valor recebido", LocalDate.now(), null);

        assertThat(prestacao.getValorRecebido()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("CT-IMP-101 - lançamento aceita categoria personalizada")
    void categoriaPersonalizada() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Prestacao prestacao = novaPrestacao(gestor, obra, "100.00");

        PrestacaoLancamento lancamento = prestacaoService.lancar(gestor, prestacao.getId(),
                "Pedágio", ontem, BigDecimal.TEN, CategoriaDespesa.OUTRO,
                "Pedágio", null, null);

        assertThat(lancamento.getCategoriaNome()).isEqualTo("Pedágio");
    }

    @Test
    @DisplayName("CT-IMP-102 - categoria de despesa personalizada pode ser cadastrada")
    void cadastrarCategoriaDespesa() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);

        var categoria = categoriaDespesaService.criar(gestor, "Combustível");

        assertThat(categoria.getNome()).isEqualTo("Combustível");
        assertThat(categoriaDespesaService.listar(gestor))
                .extracting(c -> c.getNome())
                .contains("Combustível");
    }

    @Test
    @DisplayName("CT-IMP-110 - categoria de despesa pode ser editada e atualiza os lançamentos")
    void editarCategoriaDespesa() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        var categoria = categoriaDespesaService.criar(gestor, "Combustível");
        Prestacao prestacao = novaPrestacao(gestor, obra, "100.00");
        prestacaoService.lancar(gestor, prestacao.getId(), "Gasolina", ontem,
                BigDecimal.TEN, CategoriaDespesa.OUTRO, categoria.getNome(), null, null);

        var atualizada = categoriaDespesaService.atualizar(gestor, categoria.getId(),
                "Combustível/Semana");

        assertThat(atualizada.getNome()).isEqualTo("Combustível/Semana");
        assertThat(categoriaDespesaService.listar(gestor))
                .extracting(c -> c.getNome()).contains("Combustível/Semana");
        assertThat(prestacaoService.buscarLancamento(gestor, prestacao.getId(), 1)
                .getCategoriaNome()).isEqualTo("Combustível/Semana");
    }

    @Test
    @DisplayName("CT-IMP-111 - categoria de despesa sem uso pode ser removida")
    void removerCategoriaDespesa() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        var categoria = categoriaDespesaService.criar(gestor, "Temporária");

        categoriaDespesaService.excluir(gestor, categoria.getId());

        assertThat(categoriaDespesaService.listar(gestor))
                .extracting(c -> c.getNome()).doesNotContain("Temporária");
    }

    @Test
    @DisplayName("CT-IMP-112 - categoria de despesa em uso não pode ser removida")
    void removerCategoriaEmUso() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        var categoria = categoriaDespesaService.criar(gestor, "Combustível");
        Prestacao prestacao = novaPrestacao(gestor, obra, "100.00");
        prestacaoService.lancar(gestor, prestacao.getId(), "Gasolina", ontem,
                BigDecimal.TEN, CategoriaDespesa.OUTRO, categoria.getNome(), null, null);

        assertThatThrownBy(() -> categoriaDespesaService.excluir(gestor, categoria.getId()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("em uso");
    }

    @Test
    @DisplayName("CT-IMP-56 - prestação fechada é somente leitura (D06)")
    void prestacaoFechadaSomenteLeitura() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Sessao financeiro = financeiro(obra);
        Prestacao prestacao = novaPrestacao(gestor, obra, "500.00");
        prestacaoService.lancar(gestor, prestacao.getId(), "Material", ontem,
                new BigDecimal("100.00"), CategoriaDespesa.MATERIAL, null, null);
        prestacaoService.fechar(financeiro, prestacao.getId());

        assertThatThrownBy(() -> prestacaoService.lancar(gestor, prestacao.getId(), "Outro", ontem,
                BigDecimal.TEN, CategoriaDespesa.OUTRO, null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("fechada");

        assertThatThrownBy(() -> prestacaoService.excluir(gestor, prestacao.getId(), 1))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("fechada");
    }

    @Test
    @DisplayName("CT-IMP-57 - despesa de alimentação pode ser direcionada a outra prestação aberta")
    void alimentacaoRedireciona() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Prestacao origem = novaPrestacao(gestor, obra, "1000.00");
        Prestacao destino = prestacaoService.abrir(gestor, obra.getId(), "Prestação Alimentação",
                LocalDate.now(), new BigDecimal("500.00"));

        PrestacaoLancamento lancamento = prestacaoService.lancar(gestor, origem.getId(), "Almoço",
                ontem, new BigDecimal("60.00"), CategoriaDespesa.ALIMENTACAO, null, destino.getId());

        assertThat(lancamento.getPrestacao().getId()).isEqualTo(destino.getId());
        assertThat(prestacaoService.resumo(gestor, destino.getId()).despesas())
                .isEqualByComparingTo("60.00");
        assertThat(prestacaoService.resumo(gestor, origem.getId()).despesas())
                .isEqualByComparingTo("0.00");
    }

    @Test
    @DisplayName("CT-IMP-58 - despesa com data futura é recusada (D08)")
    void despesaFutura() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);
        Prestacao prestacao = novaPrestacao(gestor, obra, "1000.00");

        assertThatThrownBy(() -> prestacaoService.lancar(gestor, prestacao.getId(), "Futuro",
                LocalDate.now().plusDays(1), BigDecimal.TEN, CategoriaDespesa.OUTRO, null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("não pode ser futura");
    }
}
