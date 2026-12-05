package br.ueg.sgo;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Funcionario;
import br.ueg.sgo.model.Fornecedor;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Pagamento;
import br.ueg.sgo.model.Usuario;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.StatusObra;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class ApiTest extends TesteBase {

    @Autowired
    private MockMvc mockMvc;

    private Cookie[] cookies;
    private String csrf;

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
                .filter(c -> c.getName().equals("SGO_CSRF"))
                .findFirst()
                .orElseThrow()
                .getValue();
    }

    private MockHttpServletRequestBuilder comSessao(MockHttpServletRequestBuilder construtor) {
        return construtor.cookie(cookies);
    }

    private MockHttpServletRequestBuilder alterando(MockHttpServletRequestBuilder construtor) {
        return construtor.cookie(cookies).header("X-CSRF-Token", csrf);
    }

    @Test
    @DisplayName("CT-IMP-65 - login via HTTP devolve perfil, obras e cookies de sessão")
    void loginHttp() throws Exception {
        Obra obra = obra("Obra A");
        usuario(Perfil.GESTOR, obra);

        MvcResult resultado = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"gestor@sgo.test","senha":"Senha123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.perfil").value("GESTOR"))
                .andExpect(jsonPath("$.obras", hasSize(1)))
                .andReturn();

        String setCookies = String.join("\n", resultado.getResponse().getHeaders("Set-Cookie"));
        assertThat(setCookies).contains("SGO_SESSAO=").contains("HttpOnly");
        assertThat(setCookies).contains("SGO_CSRF=");
        assertThat(resultado.getResponse().getCookies()).hasSize(2);
    }

    @Test
    @DisplayName("CT-IMP-66 - login inválido devolve 400 e não cria sessão")
    void loginInvalidoHttp() throws Exception {
        usuario(Perfil.ADMIN);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"admin@sgo.test","senha":"errada"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("e-mail ou senha inválidos"))
                .andExpect(header().doesNotExist("Set-Cookie"));
    }

    @Test
    @DisplayName("CT-IMP-67 - lista de obras respeita o escopo do usuário")
    void obrasPorEscopoHttp() throws Exception {
        Obra a = obra("Obra A");
        obra("Obra B");
        Usuario gestor = usuario(Perfil.GESTOR, a);
        entrar(gestor);

        mockMvc.perform(comSessao(get("/api/obras")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].nome").value("Obra A"));
    }

    @Test
    @DisplayName("CT-IMP-68 - ALMOXARIFADO recebe 403 ao consultar pagamentos")
    void pagamentosSemPermissaoHttp() throws Exception {
        Obra obra = obra("Obra A");
        Usuario almox = usuario(Perfil.ALMOXARIFADO, obra);
        entrar(almox);

        mockMvc.perform(comSessao(get("/api/pagamentos")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem").value("perfil sem permissão para esta operação"));
    }

    @Test
    @DisplayName("CT-IMP-69 - PIX não aparece no JSON para GESTOR")
    void pixOcultoNoJson() throws Exception {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Usuario gestorUsuario = usuario(Perfil.GESTOR, obra);
        Usuario financeiroUsuario = usuario(Perfil.FINANCEIRO, obra);
        Sessao gestor = sessao(gestorUsuario);
        Sessao financeiro = sessao(financeiroUsuario);

        diariaService.lancar(gestor, funcionario.getId(), LocalDate.now().minusDays(1),
                null, BigDecimal.ZERO, null);
        diariaService.fechar(financeiro, funcionario.getId(),
                LocalDate.now().minusDays(1), LocalDate.now().minusDays(1));

        entrar(gestorUsuario);
        mockMvc.perform(comSessao(get("/api/pagamentos")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].chavePix", nullValue()));

        entrar(financeiroUsuario);
        mockMvc.perform(comSessao(get("/api/pagamentos")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].chavePix", not(nullValue())));
    }

    @Test
    @DisplayName("CT-IMP-70 - diárias abertas são devolvidas em JSON")
    void diariasAbertasHttp() throws Exception {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Usuario gestor = usuario(Perfil.GESTOR, obra);

        diariaService.lancar(sessao(gestor), funcionario.getId(), LocalDate.now().minusDays(2),
                null, null, "primeira");
        entrar(gestor);

        mockMvc.perform(comSessao(get("/api/funcionarios/{id}/diarias/abertas", funcionario.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].observacao").value("primeira"))
                .andExpect(jsonPath("$[0].status").value("ABERTA"));
    }

    @Test
    @DisplayName("CT-IMP-70A - fechar todos e histórico por obra via HTTP")
    void fecharTodosEHistoricoHttp() throws Exception {
        Obra obra = obra("Obra A");
        Funcionario primeiro = funcionario(obra);
        Funcionario segundo = funcionario(obra, "11122233344");
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        Usuario financeiro = usuario(Perfil.FINANCEIRO, obra);
        LocalDate data = LocalDate.now().minusDays(1);

        diariaService.lancar(sessao(gestor), primeiro.getId(), data, null, null, null);
        diariaService.lancar(sessao(gestor), segundo.getId(), data, null, null, null);
        entrar(financeiro);

        mockMvc.perform(alterando(post("/api/diarias/fechar-todos"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"obraId": %d, "inicio": "%s", "fim": "%s"}
                                """.formatted(obra.getId(), data, data)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        pagamentoService.listar(sessao(financeiro), null, null, obra.getId(), null, null)
                .forEach(p -> pagamentoService.pagar(sessao(financeiro), p.id()));

        mockMvc.perform(comSessao(get("/api/diarias/historico")
                        .param("obraId", obra.getId().toString())
                        .param("inicio", data.toString())
                        .param("fim", data.toString())))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Total-Valor"))
                .andExpect(result -> assertThat(
                        new BigDecimal(result.getResponse().getHeader("X-Total-Valor")))
                        .isEqualByComparingTo("300.00"))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].funcionario.nome", not(nullValue())));
    }

    @Test
    @DisplayName("CT-IMP-71 - pagar diárias via HTTP gera gasto")
    void pagarHttp() throws Exception {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        Usuario financeiro = usuario(Perfil.FINANCEIRO, obra);

        diariaService.lancar(sessao(gestor), funcionario.getId(), LocalDate.now().minusDays(1),
                null, null, null);
        Pagamento pagamento = diariaService.fechar(sessao(financeiro), funcionario.getId(),
                LocalDate.now().minusDays(1), LocalDate.now().minusDays(1));
        entrar(financeiro);

        mockMvc.perform(alterando(post("/api/pagamentos/{id}/pagar", pagamento.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categoria").value("DIARIA"))
                .andExpect(jsonPath("$.valor").value(150.00));

        mockMvc.perform(alterando(post("/api/pagamentos/{id}/pagar", pagamento.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("pagamento já pago"));
    }

    @Test
    @DisplayName("CT-IMP-120 - pagar via HTTP aceita a data informada e recusa data futura")
    void pagarHttpComData() throws Exception {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        Usuario financeiro = usuario(Perfil.FINANCEIRO, obra);
        LocalDate dataPagamento = LocalDate.now().minusDays(3);

        diariaService.lancar(sessao(gestor), funcionario.getId(), LocalDate.now().minusDays(1),
                null, null, null);
        Pagamento pagamento = diariaService.fechar(sessao(financeiro), funcionario.getId(),
                LocalDate.now().minusDays(1), LocalDate.now().minusDays(1));
        entrar(financeiro);

        mockMvc.perform(alterando(post("/api/pagamentos/{id}/pagar", pagamento.getId())
                        .param("data", dataPagamento.toString())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(dataPagamento.toString()));
    }

    @Test
    @DisplayName("CT-IMP-121 - data de pagamento futura é recusada via HTTP")
    void pagarHttpDataFutura() throws Exception {
        Obra obra = obra("Obra A");
        Funcionario funcionario = funcionario(obra);
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        Usuario financeiro = usuario(Perfil.FINANCEIRO, obra);

        diariaService.lancar(sessao(gestor), funcionario.getId(), LocalDate.now().minusDays(1),
                null, null, null);
        Pagamento pagamento = diariaService.fechar(sessao(financeiro), funcionario.getId(),
                LocalDate.now().minusDays(1), LocalDate.now().minusDays(1));
        entrar(financeiro);

        mockMvc.perform(alterando(post("/api/pagamentos/{id}/pagar", pagamento.getId())
                        .param("data", LocalDate.now().plusDays(1).toString())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensagem").value("a data do pagamento não pode ser futura"));
    }

    @Test
    @DisplayName("CT78 - requisição sem sessão recebe 401")
    void semSessao() throws Exception {
        mockMvc.perform(get("/api/obras"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").value("sessão inválida ou expirada"));
    }

    @Test
    @DisplayName("CT79 - POST sem token CSRF recebe 403")
    void semCsrf() throws Exception {
        Obra obra = obra("Obra A");
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        entrar(gestor);

        mockMvc.perform(post("/api/obras")
                        .cookie(cookies)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Obra Nova"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensagem").value("token CSRF inválido"));
    }

    @Test
    @DisplayName("CT80 - POST com token CSRF errado recebe 403")
    void csrfErrado() throws Exception {
        Obra obra = obra("Obra A");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        entrar(admin);

        mockMvc.perform(post("/api/obras")
                        .cookie(cookies)
                        .header("X-CSRF-Token", "token-falso")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome":"Obra Nova"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("CT81 - logout invalida a sessão")
    void logoutInvalidaSessao() throws Exception {
        Obra obra = obra("Obra A");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        entrar(admin);

        mockMvc.perform(alterando(post("/api/auth/logout")))
                .andExpect(status().isOk());

        mockMvc.perform(comSessao(get("/api/obras")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("CT82 - token de sessão expirado deixa de autenticar")
    void sessaoExpirada() throws Exception {
        Obra obra = obra("Obra A");
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        entrar(gestor);

        jdbc.update("update sessao set expira_em = dateadd('HOUR', -1, current_timestamp)");

        mockMvc.perform(comSessao(get("/api/obras")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("CT112 - recurso inexistente devolve 404")
    void recursoInexistente() throws Exception {
        Obra obra = obra("Obra A");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        entrar(admin);

        mockMvc.perform(comSessao(get("/api/caminho-inexistente")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensagem").value("recurso não encontrado"));
    }

    @Test
    @DisplayName("CT113 - método HTTP não suportado devolve 405")
    void metodoNaoSuportado() throws Exception {
        Obra obra = obra("Obra A");
        Usuario admin = usuario(Perfil.ADMIN, obra);
        entrar(admin);

        mockMvc.perform(alterando(post("/api/obras/{id}", obra.getId())))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.mensagem").value("método HTTP não permitido para este recurso"));
    }

    @Test
    @DisplayName("exclusão de obra via HTTP remove o registro e exige ADMIN")
    void excluirObraHttp() throws Exception {
        Obra obra = obra("Obra HTTP");
        entrar(usuario(Perfil.ADMIN, obra));

        mockMvc.perform(alterando(delete("/api/obras/{id}", obra.getId())))
                .andExpect(status().isOk());
        assertThat(obras.existsById(obra.getId())).isFalse();

        Obra outra = obra("Obra HTTP 2");
        entrar(usuario(Perfil.GESTOR, "gestor-http@sgo.test", outra));
        mockMvc.perform(alterando(delete("/api/obras/{id}", outra.getId())))
                .andExpect(status().isForbidden());
        assertThat(obras.existsById(outra.getId())).isTrue();
    }

    @Test
    @DisplayName("exclusão de funcionário e fornecedor via HTTP remove os registros e exige ADMIN")
    void excluirCadastrosHttp() throws Exception {
        Obra obra = obra("Obra HTTP");
        entrar(usuario(Perfil.ADMIN, obra));
        Funcionario funcionario = funcionario(obra);
        Fornecedor fornecedor = fornecedor("Fornecedor HTTP", "11222333000181");

        mockMvc.perform(alterando(delete("/api/funcionarios/{id}", funcionario.getId())))
                .andExpect(status().isOk());
        mockMvc.perform(alterando(delete("/api/fornecedores/{id}", fornecedor.getId())))
                .andExpect(status().isOk());
        assertThat(funcionarios.existsById(funcionario.getId())).isFalse();
        assertThat(fornecedores.existsById(fornecedor.getId())).isFalse();

        Funcionario outroFuncionario = funcionario(obra, "11144477735");
        Fornecedor outroFornecedor = fornecedor("Fornecedor HTTP 2", "11222333000181");
        entrar(usuario(Perfil.GESTOR, "gestor-cadastros@sgo.test", obra));
        mockMvc.perform(alterando(delete("/api/funcionarios/{id}", outroFuncionario.getId())))
                .andExpect(status().isForbidden());
        mockMvc.perform(alterando(delete("/api/fornecedores/{id}", outroFornecedor.getId())))
                .andExpect(status().isForbidden());
        assertThat(funcionarios.existsById(outroFuncionario.getId())).isTrue();
        assertThat(fornecedores.existsById(outroFornecedor.getId())).isTrue();
    }

    @Test
    @DisplayName("inativação de obra via HTTP muda o status e some da lista padrão")
    void inativarObraHttp() throws Exception {
        Obra obra = obra("Obra HTTP");
        entrar(usuario(Perfil.ADMIN, obra));

        mockMvc.perform(alterando(patch("/api/obras/{id}/inativar", obra.getId())))
                .andExpect(status().isOk());
        assertThat(obras.findById(obra.getId()).orElseThrow().getStatus())
                .isEqualTo(StatusObra.INATIVA);

        mockMvc.perform(comSessao(get("/api/obras")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(comSessao(get("/api/obras")).param("todos", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("INATIVA"));

        mockMvc.perform(alterando(patch("/api/obras/{id}/reativar", obra.getId())))
                .andExpect(status().isOk());
        assertThat(obras.findById(obra.getId()).orElseThrow().getStatus())
                .isEqualTo(StatusObra.ATIVA);
    }

    @Test
    @DisplayName("CT83 - usuário inativo perde a sessão em curso")
    void usuarioInativadoPerdeSessao() throws Exception {
        Obra obra = obra("Obra A");
        Usuario gestor = usuario(Perfil.GESTOR, obra);
        entrar(gestor);

        Usuario registro = usuarios.findById(gestor.getId()).orElseThrow();
        registro.setStatus(br.ueg.sgo.model.StatusUsuario.INATIVO);
        usuarios.save(registro);

        mockMvc.perform(comSessao(get("/api/obras")))
                .andExpect(status().isUnauthorized());
    }
}
