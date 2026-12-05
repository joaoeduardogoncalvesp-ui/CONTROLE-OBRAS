/**
 * Exemplo de ciclo TDD com JUnit 5.
 *
 * <p>Este arquivo é apenas didático. O primeiro teste ("red") está comentado
 * porque {@code FerramentaService.contarNaObra} ainda não existe. Para praticar:</p>
 *
 * <ol>
 *   <li>Descomente o teste {@code contarFerramentasNaObra}.</li>
 *   <li>Rode {@code mvn -f backend/pom.xml -Dtest=ExemploTest test} → falha de compilação (RED).</li>
 *   <li>Crie o método mínimo no {@code FerramentaService} → GREEN.</li>
 *   <li>Refatore mantendo o teste passando.</li>
 * </ol>
 *
 * <p>O teste que já está ativo ({@code pdfFerramentasTemDataDeCriacao}) é o
 * resultado de um ciclo completo: foi escrito antes da linha
 * "Data de criação" existir no cabeçalho do PDF.</p>
 */
package br.ueg.sgo;

import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Usuario;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@AutoConfigureMockMvc
class ExemploTest extends TesteBase {

    @Autowired
    private MockMvc mockMvc;

    // ---------------------------------------------------------------- RED --
    // Teste escrito primeiro, apontando para um método que ainda não existe.
    // Serve para lembrar que o TDD começa pela expectativa, não pelo código.

    // @Test
    // @DisplayName("TDD - soma das quantidades das ferramentas na obra")
    // void contarFerramentasNaObra() {
    //     Obra obra = obra("Obra TDD");
    //     Usuario almox = usuario(Perfil.ALMOXARIFADO, obra);
    //     var serra = ferramentaService.cadastrar(sessao(almox), "Serra", "UN", null);
    //     var furadeira = ferramentaService.cadastrar(sessao(almox), "Furadeira", "UN", null);
    //     ferramentaService.ajustar(sessao(almox), serra.getId(), obra.getId(), 2);
    //     ferramentaService.ajustar(sessao(almox), furadeira.getId(), obra.getId(), 3);
    //
    //     assertThat(ferramentaService.contarNaObra(sessao(almox), obra.getId())).isEqualTo(5);
    // }

    // --------------------------------------------------------------- GREEN --
    // Teste que nasceu de um ciclo RED -> GREEN -> REFACTOR já concluído:
    // primeiro se definiu que o PDF deveria ter o cabeçalho com a data de
    // criação; só depois a implementação foi adicionada.

    @Test
    @DisplayName("TDD - PDF de ferramentas traz a data de criação no cabeçalho")
    void pdfFerramentasTemDataDeCriacao() throws Exception {
        Obra obra = obra("Obra TDD");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        var ferramenta = ferramentaService.cadastrar(sessao(admin), "Furadeira", "UN", null);
        ferramentaService.ajustar(sessao(admin), ferramenta.getId(), obra.getId(), 1);

        var login = mockMvc.perform(post("/api/auth/login")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"%s"}
                                """.formatted(admin.getEmail(), SENHA)))
                .andReturn();
        var cookies = login.getResponse().getCookies();

        byte[] pdf = mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .get("/api/obras/{id}/ferramentas/pdf", obra.getId())
                                .cookie(cookies))
                .andReturn().getResponse().getContentAsByteArray();

        String texto;
        try (org.apache.pdfbox.pdmodel.PDDocument documento =
                     org.apache.pdfbox.pdmodel.PDDocument.load(pdf)) {
            texto = new org.apache.pdfbox.text.PDFTextStripper().getText(documento);
        }

        assertThat(texto).contains("Data de criação:");
        assertThat(texto).contains("Obra TDD");
        assertThat(Arrays.stream(cookies).anyMatch(c -> c.getName().equals("SGO_SESSAO"))).isTrue();
    }
}
