package br.ueg.sgo.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Testes unitários da paginação: apenas listas em memória, sem HTTP e sem banco.
 */
@DisplayName("Paginacao (unitário)")
class PaginacaoTest {

    private static List<Integer> cemItens() {
        return IntStream.rangeClosed(1, 100).boxed().toList();
    }

    @Test
    @DisplayName("página nula usa a primeira página e o tamanho padrão")
    void paginaPadrao() {
        Pagina<Integer> pagina = Paginacao.paginar(cemItens(), null, null);

        assertThat(pagina.pagina()).isZero();
        assertThat(pagina.tamanho()).isEqualTo(Paginacao.TAMANHO_PADRAO);
        assertThat(pagina.itens()).hasSize(20).startsWith(1).endsWith(20);
        assertThat(pagina.total()).isEqualTo(100);
    }

    @Test
    @DisplayName("página negativa é tratada como primeira")
    void paginaNegativa() {
        Pagina<Integer> pagina = Paginacao.paginar(cemItens(), -3, 10);

        assertThat(pagina.pagina()).isZero();
        assertThat(pagina.itens()).startsWith(1);
    }

    @ParameterizedTest(name = "tamanho {0} cai no padrão")
    @CsvSource({"0", "-5"})
    void tamanhoInvalido(int tamanho) {
        Pagina<Integer> pagina = Paginacao.paginar(cemItens(), 0, tamanho);

        assertThat(pagina.tamanho()).isEqualTo(Paginacao.TAMANHO_PADRAO);
    }

    @Test
    @DisplayName("tamanho acima do máximo é limitado")
    void tamanhoMaximo() {
        Pagina<Integer> pagina = Paginacao.paginar(cemItens(), 0, 500);

        assertThat(pagina.tamanho()).isEqualTo(Paginacao.TAMANHO_MAXIMO);
        assertThat(pagina.itens()).hasSize(Paginacao.TAMANHO_MAXIMO);
    }

    @Test
    @DisplayName("última página traz apenas o restante")
    void ultimaPagina() {
        Pagina<Integer> pagina = Paginacao.paginar(cemItens(), 9, 10);

        assertThat(pagina.itens()).hasSize(10).startsWith(91).endsWith(100);
    }

    @Test
    @DisplayName("página além do fim devolve lista vazia sem erro")
    void paginaAlemDoFim() {
        Pagina<Integer> pagina = Paginacao.paginar(cemItens(), 50, 10);

        assertThat(pagina.itens()).isEmpty();
        assertThat(pagina.total()).isEqualTo(100);
    }

    @Test
    @DisplayName("lista vazia devolve página vazia")
    void listaVazia() {
        Pagina<Integer> pagina = Paginacao.paginar(List.of(), 0, 10);

        assertThat(pagina.itens()).isEmpty();
        assertThat(pagina.total()).isZero();
    }

    @Test
    @DisplayName("fatiar devolve a mesma fatia de paginar")
    void fatiar() {
        assertThat(Paginacao.fatiar(cemItens(), 1, 10))
                .hasSize(10)
                .startsWith(11)
                .endsWith(20);
    }

    @Nested
    @DisplayName("cabeçalhos HTTP")
    class Cabecalhos {

        @Test
        @DisplayName("preenche total, página, tamanho e número de páginas")
        void preenche() {
            var resposta = new org.springframework.mock.web.MockHttpServletResponse();

            Paginacao.cabecalhos(resposta, new Pagina<>(List.of(), 45, 1, 20));

            assertThat(resposta.getHeader("X-Total-Count")).isEqualTo("45");
            assertThat(resposta.getHeader("X-Page")).isEqualTo("1");
            assertThat(resposta.getHeader("X-Page-Size")).isEqualTo("20");
            assertThat(resposta.getHeader("X-Total-Pages")).isEqualTo("3");
        }

        @Test
        @DisplayName("sem registros o número de páginas é zero")
        void semRegistros() {
            var resposta = new org.springframework.mock.web.MockHttpServletResponse();

            Paginacao.cabecalhos(resposta, new Pagina<>(List.of(), 0, 0, 20));

            assertThat(resposta.getHeader("X-Total-Pages")).isEqualTo("0");
        }
    }
}
