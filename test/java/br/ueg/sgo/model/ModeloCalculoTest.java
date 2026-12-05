package br.ueg.sgo.model;

import br.ueg.sgo.model.Prestacao;
import br.ueg.sgo.model.PrestacaoLancamento;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Testes unitários dos cálculos do modelo: puro Java, sem Spring e sem banco.
 */
@DisplayName("Modelo (unitário)")
class ModeloCalculoTest {

    private static PrestacaoLancamento lancamento(int numero, String valor) {
        PrestacaoLancamento lancamento = new PrestacaoLancamento();
        lancamento.setNumero(numero);
        lancamento.setDescricao("Despesa " + numero);
        lancamento.setData(LocalDate.now());
        lancamento.setValor(new BigDecimal(valor));
        return lancamento;
    }

    @Test
    @DisplayName("diária soma o valor base com o adicional")
    void totalDaDiaria() {
        Diaria diaria = new Diaria();
        diaria.setValor(new BigDecimal("100.00"));
        diaria.setAdicional(new BigDecimal("25.50"));

        assertThat(diaria.total()).isEqualByComparingTo("125.50");
    }

    @Test
    @DisplayName("diária sem adicional soma apenas o valor")
    void diariaSemAdicional() {
        Diaria diaria = new Diaria();
        diaria.setValor(new BigDecimal("80.00"));

        assertThat(diaria.total()).isEqualByComparingTo("80.00");
    }

    @Test
    @DisplayName("prestação sem lançamentos tem despesa zero e saldo igual ao recebido")
    void prestacaoVazia() {
        Prestacao prestacao = new Prestacao();
        prestacao.setValorRecebido(new BigDecimal("1000.00"));

        assertThat(prestacao.totalDespesas()).isEqualByComparingTo("0.00");
        assertThat(prestacao.saldo()).isEqualByComparingTo("1000.00");
    }

    @Test
    @DisplayName("prestação soma os lançamentos e calcula o saldo")
    void prestacaoComLancamentos() {
        Prestacao prestacao = new Prestacao();
        prestacao.setValorRecebido(new BigDecimal("1000.00"));
        prestacao.getLancamentos().add(lancamento(1, "150.25"));
        prestacao.getLancamentos().add(lancamento(2, "300.00"));
        prestacao.getLancamentos().add(lancamento(3, "49.75"));

        assertThat(prestacao.totalDespesas()).isEqualByComparingTo("500.00");
        assertThat(prestacao.saldo()).isEqualByComparingTo("500.00");
    }

    @Test
    @DisplayName("prestação com gasto acima do recebido fica com saldo negativo")
    void prestacaoComEstouro() {
        Prestacao prestacao = new Prestacao();
        prestacao.setValorRecebido(new BigDecimal("100.00"));
        prestacao.getLancamentos().add(lancamento(1, "250.00"));

        assertThat(prestacao.saldo()).isEqualByComparingTo("-150.00");
    }

    @Test
    @DisplayName("prestação começa ABERTA e o default de criação é preenchido")
    void prestacaoRecemCriada() {
        Prestacao prestacao = new Prestacao();

        assertThat(prestacao.getStatus()).isEqualTo(StatusPrestacao.ABERTA);
        assertThat(prestacao.getCriadoEm()).isNotNull();
    }

    @Test
    @DisplayName("diária nasce ABERTA")
    void diariaNasceAberta() {
        assertThat(new Diaria().getStatus()).isEqualTo(StatusDiaria.ABERTA);
    }

    @Test
    @DisplayName("pagamento nasce PENDENTE e sem data de pagamento")
    void pagamentoNascePendente() {
        Pagamento pagamento = new Pagamento();

        assertThat(pagamento.getStatus()).isEqualTo(StatusPagamento.PENDENTE);
        assertThat(pagamento.getPagoEm()).isNull();
        assertThat(pagamento.getCriadoEm()).isNotNull();
    }

    @Test
    @DisplayName("pedido nasce ENVIADO com lista de itens vazia")
    void pedidoNasceEnviado() {
        PedidoOrcamento pedido = new PedidoOrcamento();

        assertThat(pedido.getStatus()).isEqualTo(StatusPedido.ENVIADO);
        assertThat(pedido.getItens()).isEmpty();
    }

    @Test
    @DisplayName("adicionar item define o vínculo com o pedido")
    void adicionarItemVinculaPedido() {
        PedidoOrcamento pedido = new PedidoOrcamento();
        PedidoItem item = new PedidoItem();
        item.setDescricao("Cimento");

        pedido.adicionarItem(item);

        assertThat(pedido.getItens()).containsExactly(item);
        assertThat(item.getPedido()).isSameAs(pedido);
    }

    @Test
    @DisplayName("fornecedor nasce ATIVO e sem contato")
    void fornecedorNasceAtivo() {
        Fornecedor fornecedor = new Fornecedor();

        assertThat(fornecedor.getStatus()).isEqualTo(StatusUsuario.ATIVO);
        assertThat(fornecedor.isAtivo()).isTrue();
        assertThat(fornecedor.temContato()).isFalse();
    }

    @Test
    @DisplayName("fornecedor com e-mail tem contato")
    void fornecedorComContato() {
        Fornecedor fornecedor = new Fornecedor();
        fornecedor.setEmail("contato@fornecedor.com");

        assertThat(fornecedor.temContato()).isTrue();
    }

    @Test
    @DisplayName("obra nasce ATIVA")
    void obraNasceAtiva() {
        assertThat(new Obra("Obra X", "Rua 1").getStatus()).isEqualTo(StatusObra.ATIVA);
    }

    @Test
    @DisplayName("ferramenta usa UN como unidade padrão")
    void ferramentaUnidadePadrao() {
        assertThat(new Ferramenta().getUnidade()).isEqualTo("UN");
    }
}
