package br.ueg.sgo.service;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.exception.AcessoNegadoException;
import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.model.CategoriaGasto;
import br.ueg.sgo.model.Gasto;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.repository.GastoRepository;
import br.ueg.sgo.repository.ObraRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Exemplo de teste unitário de service com Mockito: sem Spring, sem banco.
 *
 * <p>Este é o padrão indicado para TDD de regras de negócio — rápido o
 * suficiente para rodar a cada poucos segundos. Os testes de integração
 * continuam cobrindo o caminho completo com JPA e as migrations.</p>
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("GastoService (unitário)")
class GastoServiceTest {

    private static final long OBRA_ID = 3L;

    @Mock
    private GastoRepository gastos;

    @Mock
    private ObraRepository obras;

    @Mock
    private AcessoService acesso;

    @InjectMocks
    private GastoService service;

    private Sessao sessao;
    private Obra obra;

    @BeforeEach
    void preparar() {
        sessao = new Sessao(7L, "Financeiro", Perfil.FINANCEIRO, Set.of(OBRA_ID),
                Set.of(Permissao.GASTOS), OBRA_ID, false);
        obra = new Obra("Obra Teste", "Rua 1");
        obra.setId(OBRA_ID);
    }

    private static Gasto gasto(Obra obra, String valor) {
        Gasto gasto = new Gasto();
        gasto.setObra(obra);
        gasto.setDescricao("Despesa");
        gasto.setCategoria(CategoriaGasto.MATERIAL);
        gasto.setValor(new BigDecimal(valor));
        gasto.setData(LocalDate.now());
        return gasto;
    }

    @Nested
    @DisplayName("listar")
    class Listar {

        @Test
        @DisplayName("soma o total dos gastos e exige a permissão de Gastos")
        void somaTotal() {
            when(gastos.buscar(eq(OBRA_ID), isNull(), isNull(), isNull())).thenReturn(List.of(
                    gasto(obra, "100.00"),
                    gasto(obra, "250.50")));

            var lista = service.listar(sessao, OBRA_ID, null, null, null);

            assertThat(lista.itens()).hasSize(2);
            assertThat(lista.total()).isEqualByComparingTo("350.50");
            verify(acesso).exigirAcao(sessao, Permissao.GASTOS,
                    Perfil.FINANCEIRO, Perfil.ADMIN, Perfil.GESTOR);
            verify(acesso).exigirObra(sessao, OBRA_ID);
        }

        @Test
        @DisplayName("lista vazia resulta em total zero")
        void listaVazia() {
            when(gastos.buscar(isNull(), isNull(), isNull(), isNull())).thenReturn(List.of());

            var lista = service.listar(sessao, null, null, null, null);

            assertThat(lista.itens()).isEmpty();
            assertThat(lista.total()).isEqualByComparingTo("0");
        }

        @Test
        @DisplayName("descarta gastos de obras fora do escopo do usuário")
        void filtraPorEscopo() {
            Obra outra = new Obra("Obra Alheia", "Rua 2");
            outra.setId(99L);
            when(gastos.buscar(any(), any(), any(), any())).thenReturn(List.of(
                    gasto(obra, "10.00"),
                    gasto(outra, "999.00")));

            var lista = service.listar(sessao, null, null, null, null);

            assertThat(lista.itens()).hasSize(1);
            assertThat(lista.total()).isEqualByComparingTo("10.00");
        }

        @Test
        @DisplayName("sem permissão não consulta o repositório")
        void semPermissao() {
            doThrow(new AcessoNegadoException("sem permissão"))
                    .when(acesso).exigirAcao(sessao, Permissao.GASTOS,
                            Perfil.FINANCEIRO, Perfil.ADMIN, Perfil.GESTOR);

            assertThatThrownBy(() -> service.listar(sessao, null, null, null, null))
                    .isInstanceOf(AcessoNegadoException.class);
            verify(gastos, never()).buscar(any(), any(), any(), any());
        }

        @Test
        @DisplayName("obra fora do escopo bloqueia a consulta")
        void obraForaDoEscopo() {
            doThrow(new AcessoNegadoException("obra não liberada"))
                    .when(acesso).exigirObra(sessao, OBRA_ID);

            assertThatThrownBy(() -> service.listar(sessao, OBRA_ID, null, null, null))
                    .isInstanceOf(AcessoNegadoException.class);
            verify(gastos, never()).buscar(any(), any(), any(), any());
        }

        @Test
        @DisplayName("repassa os filtros de data exatamente como recebidos")
        void repassaFiltros() {
            LocalDate inicio = LocalDate.of(2026, 1, 1);
            LocalDate fim = LocalDate.of(2026, 1, 31);
            when(gastos.buscar(any(), any(), any(), any())).thenReturn(List.of());

            service.listar(sessao, OBRA_ID, CategoriaGasto.MATERIAL, inicio, fim);

            verify(gastos).buscar(OBRA_ID, CategoriaGasto.MATERIAL, inicio, fim);
        }
    }

    @Nested
    @DisplayName("buscarObra")
    class BuscarObra {

        @Test
        @DisplayName("devolve a obra encontrada após validar o escopo")
        void encontra() {
            when(obras.findById(OBRA_ID)).thenReturn(Optional.of(obra));

            assertThat(service.buscarObra(sessao, OBRA_ID).getNome()).isEqualTo("Obra Teste");
            verify(acesso).exigirObra(sessao, OBRA_ID);
        }

        @Test
        @DisplayName("obra inexistente gera NaoEncontradoException")
        void naoEncontrada() {
            when(obras.findById(OBRA_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.buscarObra(sessao, OBRA_ID))
                    .isInstanceOf(NaoEncontradoException.class)
                    .hasMessageContaining("obra não encontrada");
        }

        @Test
        @DisplayName("sem a ação de Gastos nem chega a buscar a obra")
        void semPermissao() {
            doThrow(new AcessoNegadoException("sem permissão"))
                    .when(acesso).exigirAcao(sessao, Permissao.GASTOS,
                            Perfil.FINANCEIRO, Perfil.ADMIN, Perfil.GESTOR);

            assertThatThrownBy(() -> service.buscarObra(sessao, OBRA_ID))
                    .isInstanceOf(AcessoNegadoException.class);
            verify(obras, never()).findById(any());
        }
    }
}
