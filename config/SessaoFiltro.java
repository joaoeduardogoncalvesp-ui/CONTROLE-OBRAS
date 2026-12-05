package br.ueg.sgo.config;

import br.ueg.sgo.service.AutenticacaoService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Exige sessão válida em todas as rotas /api (exceto login) e valida o
 * token CSRF nas requisições que alteram estado.
 */
@Component
public class SessaoFiltro extends OncePerRequestFilter {

    public static final String ATRIBUTO = "sgo.sessao";
    public static final String CABECALHO_CSRF = "X-CSRF-Token";

    private static final Set<String> METODOS_SEGUROS = Set.of("GET", "HEAD", "OPTIONS");

    /** Rotas permitidas enquanto o usuário precisa trocar a senha (D01). */
    private static final Set<String> ROTAS_PRIMEIRO_ACESSO = Set.of(
            "/api/auth/eu", "/api/auth/trocar-senha", "/api/auth/logout");

    private final AutenticacaoService autenticacao;
    private final ObjectMapper json;
    private final String cookieSessao;

    public SessaoFiltro(AutenticacaoService autenticacao,
                        ObjectMapper json,
                        @Value("${sgo.seguranca.cookie-sessao:SGO_SESSAO}") String cookieSessao) {
        this.autenticacao = autenticacao;
        this.json = json;
        this.cookieSessao = cookieSessao;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String caminho = request.getRequestURI();
        return !caminho.startsWith("/api") || caminho.equals("/api/auth/login");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Optional<AutenticacaoService.SessaoResolvida> resolvida =
                autenticacao.resolver(lerCookie(request, cookieSessao));

        if (resolvida.isEmpty()) {
            responderErro(response, 401, "sessão inválida ou expirada");
            return;
        }

        AutenticacaoService.SessaoResolvida dados = resolvida.get();
        request.setAttribute(ATRIBUTO, dados.sessao());

        if (dados.sessao().deveTrocarSenha()
                && !ROTAS_PRIMEIRO_ACESSO.contains(request.getRequestURI())) {
            responderErro(response, 403, "é necessário trocar a senha antes de continuar");
            return;
        }

        if (!METODOS_SEGUROS.contains(request.getMethod())
                && !csrfConfere(request.getHeader(CABECALHO_CSRF), dados.csrfToken())) {
            responderErro(response, 403, "token CSRF inválido");
            return;
        }

        chain.doFilter(request, response);
    }

    private boolean csrfConfere(String recebido, String esperado) {
        if (recebido == null || esperado == null) {
            return false;
        }
        return MessageDigest.isEqual(
                recebido.getBytes(StandardCharsets.UTF_8),
                esperado.getBytes(StandardCharsets.UTF_8));
    }

    private String lerCookie(HttpServletRequest request, String nome) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null || nome == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (nome.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private void responderErro(HttpServletResponse response, int status, String mensagem) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        json.writeValue(response.getWriter(), Map.of("status", status, "mensagem", mensagem));
    }
}
