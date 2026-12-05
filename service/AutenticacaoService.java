package br.ueg.sgo.service;

import br.ueg.sgo.exception.AcessoNegadoException;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.SessaoAtiva;
import br.ueg.sgo.repository.SessaoAtivaRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Emite e resolve sessões de acesso (RNF03).
 *
 * O identificador de sessão nunca é exposto ao JavaScript (cookie HttpOnly).
 * O token CSRF é entregue em cookie legível e deve ser repetido no cabeçalho
 * X-CSRF-Token em toda requisição que altera estado (double submit cookie).
 */
@Service
public class AutenticacaoService {

    private static final SecureRandom SORTEIO = new SecureRandom();

    private final SessaoAtivaRepository sessoes;
    private final AcessoService acesso;
    private final int duracaoHoras;

    public AutenticacaoService(SessaoAtivaRepository sessoes,
                               AcessoService acesso,
                               @Value("${sgo.seguranca.sessao-horas:8}") int duracaoHoras) {
        this.sessoes = sessoes;
        this.acesso = acesso;
        this.duracaoHoras = duracaoHoras;
    }

    public record RegistroSessao(String token, String csrfToken, LocalDateTime expiraEm) {
    }

    public record SessaoResolvida(Sessao sessao, String csrfToken) {
    }

    @Transactional
    public RegistroSessao abrir(Sessao sessao) {
        sessoes.deleteByExpiraEmBefore(LocalDateTime.now());

        SessaoAtiva registro = new SessaoAtiva();
        registro.setToken(novoToken());
        registro.setCsrfToken(novoToken());
        registro.setUsuarioId(sessao.usuarioId());
        registro.setObraId(sessao.obraAtual());
        registro.setExpiraEm(LocalDateTime.now().plusHours(duracaoHoras));
        sessoes.save(registro);

        return new RegistroSessao(registro.getToken(), registro.getCsrfToken(), registro.getExpiraEm());
    }

    public Optional<SessaoResolvida> resolver(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        return sessoes.findByToken(token)
                .filter(registro -> registro.getExpiraEm().isAfter(LocalDateTime.now()))
                .flatMap(registro -> {
                    try {
                        Sessao sessao = acesso.sessao(registro.getUsuarioId(), registro.getObraId());
                        return Optional.of(new SessaoResolvida(sessao, registro.getCsrfToken()));
                    } catch (AcessoNegadoException contaInvalida) {
                        return Optional.empty();
                    }
                });
    }

    @Transactional
    public Sessao definirObra(String token, Long obraId) {
        SessaoAtiva registro = sessoes.findByToken(token)
                .filter(s -> s.getExpiraEm().isAfter(LocalDateTime.now()))
                .orElseThrow(() -> new AcessoNegadoException("sessão inválida ou expirada"));
        Sessao sessao = acesso.sessao(registro.getUsuarioId(), obraId);
        if (obraId != null && !sessao.temObra(obraId)) {
            throw new AcessoNegadoException("obra não liberada para o usuário");
        }
        registro.setObraId(obraId);
        sessoes.save(registro);
        return sessao;
    }

    @Transactional
    public void encerrar(String token) {
        if (token != null && !token.isBlank()) {
            sessoes.deleteByToken(token);
        }
    }

    @Transactional
    public void encerrarSessoesDoUsuario(Long usuarioId) {
        sessoes.deleteByUsuarioId(usuarioId);
    }

    public int duracaoHoras() {
        return duracaoHoras;
    }

    private String novoToken() {
        byte[] bytes = new byte[32];
        SORTEIO.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
