package br.ueg.sgo;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.exception.RegraNegocioException;
import br.ueg.sgo.model.Fornecedor;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.TipoDocumento;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Fornecedores por obra")
class FornecedorObraTest extends TesteBase {

    private static final String CPF_A = "52998224725";
    private static final String CPF_B = "11144477735";

    @Test
    @DisplayName("lista somente os fornecedores vinculados à obra selecionada")
    void filtraPorObra() {
        Obra a = obra("Obra A");
        Obra b = obra("Obra B");
        Sessao admin = admin();

        Fornecedor fornecedorA = criar(admin, "Fornecedor A", CPF_A, Set.of(a.getId()));
        Fornecedor fornecedorB = criar(admin, "Fornecedor B", CPF_B, Set.of(b.getId()));

        assertThat(fornecedorService.listarFornecedores(admin, false, a.getId()))
                .extracting(Fornecedor::getId)
                .containsExactly(fornecedorA.getId());
        assertThat(fornecedorService.listarFornecedores(admin, false, b.getId()))
                .extracting(Fornecedor::getId)
                .containsExactly(fornecedorB.getId());
        assertThat(fornecedorService.listarFornecedores(admin, false, null))
                .extracting(Fornecedor::getId)
                .containsExactlyInAnyOrder(fornecedorA.getId(), fornecedorB.getId());
    }

    @Test
    @DisplayName("atualiza as obras do fornecedor e respeita inativos")
    void atualizaObrasEStatus() {
        Obra a = obra("Obra A");
        Obra b = obra("Obra B");
        Sessao admin = admin();
        Fornecedor fornecedor = criar(admin, "Fornecedor A", CPF_A, Set.of(a.getId()));

        fornecedorService.atualizarFornecedor(admin, fornecedor.getId(), "Fornecedor A",
                TipoDocumento.CPF, CPF_A, null, null, null, null, null, Set.of(b.getId()));

        assertThat(fornecedorService.listarFornecedores(admin, false, a.getId())).isEmpty();
        assertThat(fornecedorService.listarFornecedores(admin, false, b.getId()))
                .extracting(Fornecedor::getId)
                .containsExactly(fornecedor.getId());

        fornecedorService.inativarFornecedor(admin, fornecedor.getId());
        assertThat(fornecedorService.listarFornecedores(admin, false, b.getId())).isEmpty();
        assertThat(fornecedorService.listarFornecedores(admin, true, b.getId()))
                .extracting(Fornecedor::getId)
                .containsExactly(fornecedor.getId());
    }

    @Test
    @DisplayName("exige ao menos uma obra no cadastro de fornecedor")
    void exigeObra() {
        Sessao admin = admin();

        assertThatThrownBy(() -> criar(admin, "Sem Obra", CPF_A, Set.of()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessage("selecione ao menos uma obra para o fornecedor");
    }

    private Fornecedor criar(Sessao sessao, String nome, String cpf, Set<Long> obras) {
        return fornecedorService.criarFornecedor(sessao, nome, TipoDocumento.CPF, cpf,
                null, null, null, null, null, obras);
    }
}
