package br.ueg.sgo;

import br.ueg.sgo.model.Funcionario;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Pagamento;
import br.ueg.sgo.model.Usuario;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.service.ExportacaoService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class ExportacaoTest extends TesteBase {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ExportacaoService exportacao;

    private Cookie[] cookies;

    private void entrar(Usuario usuario) throws Exception {
        MvcResult resultado = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"%s"}
                                """.formatted(usuario.getEmail(), SENHA)))
                .andExpect(status().isOk())
                .andReturn();
        cookies = resultado.getResponse().getCookies();
    }

    private Pagamento diariaPaga() {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        Usuario financeiro = usuario(Perfil.FINANCEIRO, obra);

        diariaService.lancar(sessao(gestor), funcionario.getId(), LocalDate.now().minusDays(1),
                null, null, "diária teste");
        Pagamento pagamento = diariaService.fechar(sessao(financeiro), funcionario.getId(),
                LocalDate.now().minusDays(1), LocalDate.now().minusDays(1));
        pagamentoService.pagar(sessao(financeiro), pagamento.getId());
        return pagamento;
    }

    @Test
    @DisplayName("CT89 - gastos são exportados em CSV com BOM e total")
    void exportaGastos() throws Exception {
        diariaPaga();
        entrar(usuarios.findByEmailIgnoreCase("financeiro@sgo.test").orElseThrow());

        byte[] csv = mockMvc.perform(get("/api/gastos.csv").cookie(cookies))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"gastos.csv\""))
                .andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
                .andReturn().getResponse().getContentAsByteArray();

        String texto = new String(csv, StandardCharsets.UTF_8);
        assertThat(texto).startsWith("\uFEFFData;Obra;Categoria;Descrição;Valor (R$)");
        assertThat(texto).contains("Obra A;DIARIA;").contains(";150,00");
        assertThat(texto).contains("Total;;;;150,00");
    }

    @Test
    @DisplayName("CT90 - pagamentos são exportados e o PIX acompanha a permissão")
    void exportaPagamentos() throws Exception {
        diariaPaga();
        Usuario gestor = usuarios.findByEmailIgnoreCase("gestor@sgo.test").orElseThrow();
        Usuario financeiro = usuarios.findByEmailIgnoreCase("financeiro@sgo.test").orElseThrow();

        entrar(gestor);
        String comoGestor = new String(mockMvc.perform(get("/api/pagamentos.csv").cookie(cookies))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);

        entrar(financeiro);
        String comoFinanceiro = new String(mockMvc.perform(get("/api/pagamentos.csv").cookie(cookies))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);

        assertThat(comoGestor).startsWith("\uFEFFInício;Fim;Tipo;Favorecido");
        assertThat(comoFinanceiro).contains("pix@obra.test");
        assertThat(comoGestor).doesNotContain("pix@obra.test");
        assertThat(comoFinanceiro).contains(";PAGO;");
    }

    @Test
    @DisplayName("CT91 - perfil sem permissão não exporta gastos")
    void exportacaoProtegida() throws Exception {
        Obra obra = obra("Obra A");
        Usuario almox = usuario(Perfil.ALMOXARIFADO, obra);
        entrar(almox);

        mockMvc.perform(get("/api/gastos.csv").cookie(cookies))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("CT92 - exportação escapa campos com ponto e vírgula")
    void escapaCampos() {
        Obra obra = obra("Obra A");
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        Usuario financeiro = usuario(Perfil.FINANCEIRO, obra);
        br.ueg.sgo.model.Prestacao prestacao = prestacaoService.abrir(sessao(gestor), obra.getId(),
                "Prestação de julho", LocalDate.now(), new BigDecimal("500.00"));
        prestacaoService.lancar(sessao(gestor), prestacao.getId(), "Material; especial",
                LocalDate.now().minusDays(1), new BigDecimal("120.00"),
                br.ueg.sgo.model.CategoriaDespesa.MATERIAL, null, null);
        prestacaoService.fechar(sessao(financeiro), prestacao.getId());

        ExportacaoService.ArquivoCsv arquivo = exportacao.gastos(sessao(financeiro), obra.getId(),
                null, null, null);

        assertThat(arquivo.conteudo()).contains("\"Material; especial\"");
        assertThat(arquivo.nome()).isEqualTo("gastos.csv");
        assertThat(arquivo.bytes()).isNotEmpty();
        assertThat(exportacao.pagamentos(sessao(financeiro), null, null, obra.getId(), null, null).conteudo())
                .contains("Início;Fim;Tipo");
    }
}
