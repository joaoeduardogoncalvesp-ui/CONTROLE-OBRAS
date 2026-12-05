package br.ueg.sgo;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.exception.AcessoNegadoException;
import br.ueg.sgo.exception.RegraNegocioException;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Usuario;
import br.ueg.sgo.service.AnexoService;
import br.ueg.sgo.service.BackupService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@DisplayName("Configurações: backup, exportação e importação")
class ConfiguracaoTest extends TesteBase {

    @Autowired
    private BackupService backup;

    @Autowired
    private AnexoService anexos;

    @Autowired
    private MockMvc mockMvc;

    private Cookie[] cookies;
    private String csrf;

    @BeforeEach
    void limparAnexos() throws IOException {
        apagarConteudo(anexos.pasta());
    }

    private void apagarConteudo(Path pasta) throws IOException {
        if (!Files.isDirectory(pasta)) {
            return;
        }
        List<Path> arquivos;
        try (Stream<Path> lista = Files.list(pasta)) {
            arquivos = lista.toList();
        }
        for (Path arquivo : arquivos) {
            Files.deleteIfExists(arquivo);
        }
    }

    @Test
    @DisplayName("exporta e importa todos os dados e anexos, substituindo o que existia")
    void exportaEImportaTudo() throws Exception {
        Sessao admin = admin();
        Obra obra = obra("Obra Central");
        funcionario(obra);
        fornecedor("Fornecedor Central", "11222333000181");
        diariaService.lancar(admin, funcionarios.findAll().get(0).getId(),
                LocalDate.now().minusDays(1), new BigDecimal("150.00"),
                BigDecimal.ZERO, "diária de teste");

        Path comprovante = anexos.pasta().resolve("comprovante-teste.png");
        Files.write(comprovante, new byte[]{10, 20, 30});
        jdbc.update("insert into anexo (tipo_origem, origem_id, caminho, content_type, tamanho) "
                        + "values (?, ?, ?, ?, ?)",
                "LANCAMENTO", 1L, comprovante.toString(), "image/png", 3L);

        long obraId = obra.getId();
        BackupService.Pacote pacote = backup.exportarTudo(admin);
        assertThat(pacote.arquivos()).isEqualTo(1);
        assertThat(pacote.registros().get("obra")).isEqualTo(1);
        assertThat(pacote.registros().get("diaria")).isEqualTo(1);

        // Sujeira que deve desaparecer com a restauração.
        obra("Obra Temporária");
        Files.delete(comprovante);

        BackupService.ImportacaoResultado resultado = backup.importar(admin,
                new MockMultipartFile("arquivo", "sgo-backup.zip", "application/zip", pacote.zip()));

        assertThat(resultado.arquivos()).isEqualTo(1);
        assertThat(obras.count()).isEqualTo(1);
        assertThat(obras.findById(obraId)).isPresent();
        assertThat(obras.findAll()).extracting(Obra::getNome).containsExactly("Obra Central");
        assertThat(funcionarios.count()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from diaria", Integer.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from fornecedor", Integer.class)).isEqualTo(1);
        assertThat(Files.exists(comprovante)).isTrue();
        assertThat(Files.readAllBytes(comprovante)).containsExactly(10, 20, 30);
        assertThat(jdbc.queryForObject("select caminho from anexo", String.class))
                .isEqualTo(comprovante.toString());
        assertThat(jdbc.queryForObject("select count(*) from sessao", Integer.class)).isZero();
    }

    @Test
    @DisplayName("exporta somente os dados em JSON e restaura preservando os IDs")
    void exportaSomenteDados() {
        Sessao admin = admin();
        Obra obra = obra("Obra JSON");
        long obraId = obra.getId();

        byte[] json = backup.exportarDados(admin);
        assertThat(json).isNotEmpty();

        obra("Obra Extra");
        backup.importar(admin,
                new MockMultipartFile("arquivo", "dados.json", "application/json", json));

        assertThat(obras.count()).isEqualTo(1);
        assertThat(obras.findById(obraId)).isPresent();
        assertThat(obras.findAll().get(0).getNome()).isEqualTo("Obra JSON");
    }

    @Test
    @DisplayName("exporta mesmo quando a pasta de anexos foi removida, recriando-a vazia")
    void exportaSemPastaDeAnexos() throws Exception {
        Sessao admin = admin();
        obra("Obra sem anexos");
        apagarConteudo(anexos.pasta());
        Files.deleteIfExists(anexos.pasta());

        BackupService.Pacote pacote = backup.exportarTudo(admin);

        assertThat(pacote.arquivos()).isZero();
        assertThat(pacote.zip()).isNotEmpty();
        assertThat(Files.isDirectory(anexos.pasta())).isTrue();
    }

    @Test
    @DisplayName("bloqueia exportação e importação para quem não é ADMIN")
    void somenteAdmin() {
        Obra obra = obra("Obra restrita");
        Sessao gestor = gestor(obra);

        assertThatThrownBy(() -> backup.exportarTudo(gestor)).isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> backup.exportarDados(gestor)).isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> backup.importar(gestor, arquivo("{\"formato\":\"sgo-backup\"}",
                "application/json"))).isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    @DisplayName("recusa arquivo que não é backup do SGO")
    void arquivoInvalido() {
        Sessao admin = admin();
        assertThatThrownBy(() -> backup.importar(admin,
                arquivo("conteúdo qualquer", "text/plain")))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> backup.importar(admin,
                arquivo("{\"formato\": \"outro\"}", "application/json")))
                .isInstanceOf(RegraNegocioException.class);
        assertThatThrownBy(() -> backup.importar(admin,
                arquivo("{\"formato\": \"sgo-backup\", \"versao\": 99, \"tabelas\": {}}",
                        "application/json")))
                .isInstanceOf(RegraNegocioException.class);
    }

    @Test
    @DisplayName("baixa o backup e importa o arquivo via HTTP, somente para ADMIN")
    void endpointsHttp() throws Exception {
        obra("Obra HTTP");
        Usuario admin = usuario(Perfil.ADMIN);
        entrar(admin);

        MvcResult exportado = mockMvc.perform(get("/api/configuracao/exportar").cookie(cookies))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/zip"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString(".zip")))
                .andReturn();

        mockMvc.perform(get("/api/configuracao/exportar.json").cookie(cookies))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString(".json")));

        obra("Obra que será substituída");
        mockMvc.perform(alterando(multipart("/api/configuracao/importar")
                        .file(new MockMultipartFile("arquivo", "backup.zip", "application/zip",
                                exportado.getResponse().getContentAsByteArray()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.registros.obra").value(1))
                .andExpect(jsonPath("$.arquivos").value(0));

        assertThat(obras.count()).isEqualTo(1);
        assertThat(obras.findAll().get(0).getNome()).isEqualTo("Obra HTTP");

        // A importação encerra todas as sessões, inclusive a de quem importou.
        mockMvc.perform(get("/api/configuracao/exportar").cookie(cookies))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("responde 403 para perfil sem permissão nos endpoints")
    void endpointsNegados() throws Exception {
        Obra obra = obra("Obra do gestor");
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        entrar(gestor);

        mockMvc.perform(get("/api/configuracao/exportar").cookie(cookies))
                .andExpect(status().isForbidden());
        mockMvc.perform(alterando(multipart("/api/configuracao/importar")
                        .file(new MockMultipartFile("arquivo", "backup.json",
                                "application/json", "{}".getBytes(StandardCharsets.UTF_8)))))
                .andExpect(status().isForbidden());
    }

    private void entrar(Usuario usuario) throws Exception {
        MvcResult resultado = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","senha":"%s"}
                                """.formatted(usuario.getEmail(), SENHA)))
                .andExpect(status().isOk())
                .andReturn();
        cookies = resultado.getResponse().getCookies();
        csrf = Arrays.stream(cookies)
                .filter(cookie -> cookie.getName().equals("SGO_CSRF"))
                .findFirst()
                .orElseThrow()
                .getValue();
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder alterando(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder construtor) {
        return construtor.cookie(cookies).header("X-CSRF-Token", csrf);
    }

    private MockMultipartFile arquivo(String conteudo, String tipo) {
        return new MockMultipartFile("arquivo", "backup",
                tipo, conteudo.getBytes(StandardCharsets.UTF_8));
    }
}
