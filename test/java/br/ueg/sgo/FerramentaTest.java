package br.ueg.sgo;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Ferramenta;
import br.ueg.sgo.model.FerramentaObra;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.exception.AcessoNegadoException;
import br.ueg.sgo.service.FerramentaService;
import br.ueg.sgo.exception.RegraNegocioException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FerramentaTest extends TesteBase {

    @Test
    @DisplayName("CT-IMP-59 - cadastro de ferramenta")
    void cadastrarFerramenta() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);

        Ferramenta ferramenta = ferramentaService.cadastrar(almox, "Furadeira", "UN", null);

        assertThat(ferramenta.getId()).isNotNull();
        assertThat(ferramenta.getNome()).isEqualTo("Furadeira");
    }

    @Test
    @DisplayName("CT-IMP-60 - nome de ferramenta é único, ignorando maiúsculas")
    void nomeDuplicado() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        ferramentaService.cadastrar(almox, "Furadeira", "UN", null);

        assertThatThrownBy(() -> ferramentaService.cadastrar(almox, "furadeira", null, null))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("já existe");
    }

    @Test
    @DisplayName("CT-IMP-61 - ajuste de quantidade por obra")
    void ajustarQuantidade() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Ferramenta ferramenta = ferramentaService.cadastrar(almox, "Furadeira", "UN", null);

        FerramentaObra registro = ferramentaService.ajustar(almox, ferramenta.getId(), obra.getId(), 3);

        assertThat(registro.getQuantidade()).isEqualTo(3);
        assertThat(ferramentaService.listar(almox, obra.getId())).singleElement()
                .extracting(FerramentaService.FerramentaView::quantidadeNaObra)
                .isEqualTo(3);
    }

    @Test
    @DisplayName("CT-IMP-62 - quantidade negativa é recusada")
    void quantidadeNegativa() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Ferramenta ferramenta = ferramentaService.cadastrar(almox, "Furadeira", "UN", null);

        assertThatThrownBy(() -> ferramentaService.ajustar(almox, ferramenta.getId(), obra.getId(), -1))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("negativa");
    }

    @Test
    @DisplayName("CT-IMP-64 - GESTOR não cadastra ferramenta")
    void gestorNaoCadastra() {
        Obra obra = obra("Obra A");
        Sessao gestor = gestor(obra);

        assertThatThrownBy(() -> ferramentaService.cadastrar(gestor, "Furadeira", null, null))
                .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    @DisplayName("CT-IMP-103 - ferramenta pode ser editada e excluída")
    void editarEExcluirFerramenta() {
        Obra obra = obra("Obra A");
        Sessao almox = almoxarifado(obra);
        Ferramenta ferramenta = ferramentaService.cadastrar(almox, "Furadeira", "UN", null);
        ferramentaService.ajustar(almox, ferramenta.getId(), obra.getId(), 2);

        Ferramenta atualizada = ferramentaService.atualizar(almox, ferramenta.getId(),
                "Furadeira Bosch", "UN", "Nova");

        assertThat(atualizada.getNome()).isEqualTo("Furadeira Bosch");

        ferramentaService.excluir(almox, ferramenta.getId());

        assertThat(ferramentaService.listar(almox, obra.getId())).isEmpty();
    }
}
