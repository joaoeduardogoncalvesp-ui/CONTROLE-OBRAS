package br.ueg.sgo;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.exception.AcessoNegadoException;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.model.Usuario;
import br.ueg.sgo.service.AcessoService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Arrays;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
@DisplayName("Permissões de tela por usuário")
class PermissaoTest extends TesteBase {

    @Autowired
    private MockMvc mockMvc;

    private Cookie[] cookies;
    private String csrf;

    @Test
    @DisplayName("ADMIN tem acesso total independentemente das permissões gravadas")
    void adminTemAcessoTotal() {
        Sessao admin = admin();

        assertThat(admin.permissoes()).containsExactlyInAnyOrder(Permissao.values());
        assertThat(admin.temPermissao(Permissao.PAINEL)).isTrue();
        assertThat(admin.temPermissao(Permissao.FUNCIONARIOS)).isTrue();
    }

    @Test
    @DisplayName("usuário personalizado recebe somente as permissões marcadas")
    void usuarioRecebeSomentePermissoesMarcadas() {
        Obra obra = obra("Obra A");
        Usuario usuario = usuarioComPermissoes("diarista@sgo.test",
                Set.of(Permissao.DIARIAS, Permissao.GASTOS), obra);

        Sessao sessao = sessao(usuario);

        assertThat(sessao.perfil()).isEqualTo(Perfil.USUARIO);
        assertThat(sessao.permissoes())
                .containsExactlyInAnyOrder(Permissao.DIARIAS, Permissao.GASTOS);
        assertThat(sessao.temPermissao(Permissao.DIARIAS)).isTrue();
        assertThat(sessao.temPermissao(Permissao.PAGAMENTOS)).isFalse();
        assertThat(acesso.login("diarista@sgo.test", SENHA).permissoes())
                .containsExactlyInAnyOrder(Permissao.DIARIAS, Permissao.GASTOS);
    }

    @Test
    @DisplayName("usuário sem a permissão da tela recebe acesso negado")
    void usuarioSemPermissaoRecebeAcessoNegado() {
        Obra obra = obra("Obra A");
        Sessao sessao = sessao(usuarioComPermissoes("sem-gastos@sgo.test",
                Set.of(Permissao.DIARIAS), obra));

        assertThatThrownBy(() -> gastoService.listar(sessao, obra.getId(), null, null, null))
                .isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> pagamentoService.listar(sessao, null, null, null, null, null))
                .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    @DisplayName("usuário com a permissão da tela consegue consultar os dados")
    void usuarioComPermissaoAcessaTela() {
        Obra obra = obra("Obra A");
        Sessao sessao = sessao(usuarioComPermissoes("gastos@sgo.test",
                Set.of(Permissao.GASTOS), obra));

        assertThat(gastoService.listar(sessao, obra.getId(), null, null, null)).isNotNull();
    }

    @Test
    @DisplayName("lista usuários filtrados pela obra selecionada, mantendo administradores")
    void listaUsuariosPorObra() {
        Obra a = obra("Obra A");
        Obra b = obra("Obra B");
        Sessao admin = admin();
        Usuario usuarioA = usuarioComPermissoes("usuario-a@sgo.test", Set.of(Permissao.PAINEL), a);
        Usuario usuarioB = usuarioComPermissoes("usuario-b@sgo.test", Set.of(Permissao.PAINEL), b);

        assertThat(acesso.listar(admin, a.getId()))
                .extracting(AcessoService.UsuarioView::email)
                .contains("admin@sgo.test", usuarioA.getEmail())
                .doesNotContain(usuarioB.getEmail());
        assertThat(acesso.listar(admin, null))
                .extracting(AcessoService.UsuarioView::email)
                .contains(usuarioA.getEmail(), usuarioB.getEmail());
    }

    @Test
    @DisplayName("ADMIN cadastra usuário com permissões e a sessão do novo usuário as reflete")
    void cadastraUsuarioComPermissoesViaHttp() throws Exception {
        Obra obra = obra("Obra A");
        entrar(usuario(Perfil.ADMIN));

        mockMvc.perform(alterando(post("/api/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Operador","email":"operador@sgo.test",
                                 "perfil":"USUARIO","obras":[%d],
                                 "permissoes":["DIARIAS","FUNCIONARIOS"]}
                                """.formatted(obra.getId()))))
                .andExpect(status().isOk());

        Usuario criado = usuarios.findByEmailIgnoreCase("operador@sgo.test").orElseThrow();
        assertThat(criado.getPerfil()).isEqualTo(Perfil.USUARIO);
        assertThat(criado.getPermissoes())
                .containsExactlyInAnyOrder(Permissao.DIARIAS, Permissao.FUNCIONARIOS);
        assertThat(sessao(criado).permissoes())
                .containsExactlyInAnyOrder(Permissao.DIARIAS, Permissao.FUNCIONARIOS);

        mockMvc.perform(get("/api/usuarios").cookie(cookies))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].email", hasItem("operador@sgo.test")));
    }

    @Test
    @DisplayName("ADMIN altera as permissões de um usuário existente")
    void alteraPermissoesViaHttp() throws Exception {
        Obra obra = obra("Obra A");
        Usuario operador = usuarioComPermissoes("editar-permissoes@sgo.test",
                Set.of(Permissao.PAINEL), obra);
        entrar(usuario(Perfil.ADMIN));

        mockMvc.perform(alterando(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .put("/api/usuarios/" + operador.getId())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Operador","email":"editar-permissoes@sgo.test",
                                 "perfil":"USUARIO","obras":[%d],
                                 "permissoes":["COMPRAS","FORNECEDORES"]}
                                """.formatted(obra.getId()))))
                .andExpect(status().isOk());

        Usuario atualizado = usuarios.findById(operador.getId()).orElseThrow();
        assertThat(atualizado.getPermissoes())
                .containsExactlyInAnyOrder(Permissao.COMPRAS, Permissao.FORNECEDORES);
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
}
