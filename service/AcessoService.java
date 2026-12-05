package br.ueg.sgo.service;

import br.ueg.sgo.exception.AcessoNegadoException;
import br.ueg.sgo.exception.NaoEncontradoException;
import br.ueg.sgo.exception.RegraNegocioException;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Usuario;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;
import br.ueg.sgo.model.StatusObra;
import br.ueg.sgo.model.StatusUsuario;
import br.ueg.sgo.repository.AuditoriaRepository;
import br.ueg.sgo.repository.ObraRepository;
import br.ueg.sgo.repository.SessaoAtivaRepository;
import br.ueg.sgo.repository.UsuarioRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
public class AcessoService {

    private static final SecureRandom SORTEIO = new SecureRandom();

    private final UsuarioRepository usuarios;
    private final ObraRepository obras;
    private final SessaoAtivaRepository sessoes;
    private final AuditoriaRepository auditorias;
    private final PasswordEncoder encoder;
    private final int senhaMinima;

    public AcessoService(UsuarioRepository usuarios,
                         ObraRepository obras,
                         SessaoAtivaRepository sessoes,
                         AuditoriaRepository auditorias,
                         PasswordEncoder encoder,
                         @Value("${sgo.seguranca.senha-minima:8}") int senhaMinima) {
        this.usuarios = usuarios;
        this.obras = obras;
        this.sessoes = sessoes;
        this.auditorias = auditorias;
        this.encoder = encoder;
        this.senhaMinima = senhaMinima;
    }

    public record UsuarioView(Long id, String nome, String email, Perfil perfil,
                              StatusUsuario status, boolean deveTrocarSenha, Set<Long> obras,
                              Set<Permissao> permissoes, java.time.LocalDateTime criadoEm) {
    }

    @Transactional(readOnly = true)
    public Sessao login(String email, String senha) {
        if (email == null || email.isBlank() || senha == null) {
            throw new RegraNegocioException("e-mail ou senha inválidos");
        }
        Usuario usuario = usuarios.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new RegraNegocioException("e-mail ou senha inválidos"));

        if (usuario.getStatus() != StatusUsuario.ATIVO) {
            throw new AcessoNegadoException("conta desativada");
        }
        if (senha == null || !encoder.matches(senha, usuario.getSenhaHash())) {
            throw new RegraNegocioException("e-mail ou senha inválidos");
        }
        return montarSessao(usuario, null);
    }

    @Transactional(readOnly = true)
    public Sessao sessao(long usuarioId) {
        return sessao(usuarioId, null);
    }

    @Transactional(readOnly = true)
    public Sessao sessao(long usuarioId, Long obraAtual) {
        Usuario usuario = usuarios.findById(usuarioId)
                .orElseThrow(() -> new AcessoNegadoException("sessão inválida"));
        if (usuario.getStatus() != StatusUsuario.ATIVO) {
            throw new AcessoNegadoException("conta desativada");
        }
        return montarSessao(usuario, obraAtual);
    }

    private Sessao montarSessao(Usuario usuario, Long obraAtual) {
        Set<Long> ids = new HashSet<>();
        usuario.getObras().stream()
                .filter(obra -> obra.getStatus() == StatusObra.ATIVA)
                .forEach(obra -> ids.add(obra.getId()));
        Long selecionada = obraAtual;
        if (selecionada != null && usuario.getPerfil() != Perfil.ADMIN && !ids.contains(selecionada)) {
            selecionada = null;
        }
        return new Sessao(usuario.getId(), usuario.getNome(), usuario.getPerfil(), ids,
                permissoesEfetivas(usuario), selecionada, usuario.isDeveTrocarSenha());
    }

    private Set<Permissao> permissoesEfetivas(Usuario usuario) {
        if (usuario.getPerfil() == Perfil.ADMIN) {
            return Collections.unmodifiableSet(EnumSet.allOf(Permissao.class));
        }
        Set<Permissao> permissoes = EnumSet.noneOf(Permissao.class);
        if (usuario.getPerfil() == Perfil.USUARIO) {
            permissoes.addAll(usuario.getPermissoes());
        } else if (usuario.getPermissoes().isEmpty()) {
            permissoes.addAll(Permissao.padrao(usuario.getPerfil()));
        } else {
            permissoes.addAll(usuario.getPermissoes());
        }
        return Collections.unmodifiableSet(permissoes);
    }

    @Transactional
    public String criarUsuario(Sessao sessao, String nome, String email, Perfil perfil,
                               Set<Long> obrasPermitidas) {
        return criarUsuario(sessao, nome, email, perfil, obrasPermitidas, null);
    }

    @Transactional
    public String criarUsuario(Sessao sessao, String nome, String email, Perfil perfil,
                               Set<Long> obrasPermitidas, Set<Permissao> permissoes) {
        exigirPerfil(sessao, Perfil.ADMIN);
        if (nome == null || nome.isBlank() || email == null || email.isBlank() || perfil == null) {
            throw new RegraNegocioException("nome, e-mail e perfil são obrigatórios");
        }
        usuarios.findByEmailIgnoreCase(email).ifPresent(u -> {
            throw new RegraNegocioException("e-mail já cadastrado");
        });

        String temporaria = senhaTemporaria();
        Usuario usuario = new Usuario(nome.trim(), email.trim().toLowerCase(), encoder.encode(temporaria), perfil);
        usuario.setStatus(StatusUsuario.ATIVO);
        usuario.setDeveTrocarSenha(true);
        aplicarPermissoes(usuario, permissoes);
        adicionarObras(usuario, obrasPermitidas);
        usuarios.save(usuario);
        return temporaria;
    }

    @Transactional
    public UsuarioView atualizarUsuario(Sessao sessao, Long usuarioId, String nome, String email,
                                        Perfil perfil, Set<Long> obrasPermitidas) {
        return atualizarUsuario(sessao, usuarioId, nome, email, perfil, obrasPermitidas, null);
    }

    @Transactional
    public UsuarioView atualizarUsuario(Sessao sessao, Long usuarioId, String nome, String email,
                                        Perfil perfil, Set<Long> obrasPermitidas,
                                        Set<Permissao> permissoes) {
        exigirPerfil(sessao, Perfil.ADMIN);
        Usuario usuario = usuarios.findById(usuarioId)
                .orElseThrow(() -> new NaoEncontradoException("usuário não encontrado"));

        if (nome == null || nome.isBlank() || email == null || email.isBlank() || perfil == null) {
            throw new RegraNegocioException("nome, e-mail e perfil são obrigatórios");
        }
        usuarios.findByEmailIgnoreCase(email).ifPresent(outro -> {
            if (!outro.getId().equals(usuarioId)) {
                throw new RegraNegocioException("e-mail já cadastrado");
            }
        });

        if (usuario.getPerfil() == Perfil.ADMIN && perfil != Perfil.ADMIN) {
            protegerUltimoAdmin(usuario);
        }

        usuario.setNome(nome.trim());
        usuario.setEmail(email.trim().toLowerCase());
        usuario.setPerfil(perfil);
        aplicarPermissoes(usuario, permissoes);
        if (obrasPermitidas != null) {
            usuario.getObras().clear();
            adicionarObras(usuario, obrasPermitidas);
        }
        usuarios.save(usuario);
        return view(usuario);
    }

    private void aplicarPermissoes(Usuario usuario, Set<Permissao> permissoes) {
        if (permissoes == null) {
            return;
        }
        usuario.getPermissoes().clear();
        if (usuario.getPerfil() != Perfil.ADMIN) {
            usuario.getPermissoes().addAll(permissoes);
        }
    }

    private void adicionarObras(Usuario usuario, Set<Long> obrasPermitidas) {
        if (obrasPermitidas == null) {
            return;
        }
        for (Long id : obrasPermitidas) {
            if (id == null) {
                continue;
            }
            Obra obra = obras.findById(id)
                    .orElseThrow(() -> new NaoEncontradoException("obra não encontrada: " + id));
            usuario.getObras().add(obra);
        }
    }

    @Transactional
    public String redefinirSenha(Sessao sessao, Long usuarioId) {
        exigirPerfil(sessao, Perfil.ADMIN);
        Usuario usuario = usuarios.findById(usuarioId)
                .orElseThrow(() -> new NaoEncontradoException("usuário não encontrado"));
        String temporaria = senhaTemporaria();
        usuario.setSenhaHash(encoder.encode(temporaria));
        usuario.setDeveTrocarSenha(true);
        usuarios.save(usuario);
        return temporaria;
    }

    @Transactional
    public void desativar(Sessao sessao, Long usuarioId) {
        exigirPerfil(sessao, Perfil.ADMIN);
        Usuario usuario = usuarios.findById(usuarioId)
                .orElseThrow(() -> new NaoEncontradoException("usuário não encontrado"));

        if (usuario.getPerfil() == Perfil.ADMIN && usuario.getStatus() == StatusUsuario.ATIVO) {
            protegerUltimoAdmin(usuario);
        }
        usuario.setStatus(StatusUsuario.INATIVO);
        usuarios.save(usuario);
    }

    @Transactional
    public void reativar(Sessao sessao, Long usuarioId) {
        exigirPerfil(sessao, Perfil.ADMIN);
        Usuario usuario = usuarios.findById(usuarioId)
                .orElseThrow(() -> new NaoEncontradoException("usuário não encontrado"));
        usuario.setStatus(StatusUsuario.ATIVO);
        usuarios.save(usuario);
    }

    @Transactional
    public void excluirUsuario(Sessao sessao, Long usuarioId) {
        exigirPerfil(sessao, Perfil.ADMIN);
        if (usuarioId == sessao.usuarioId()) {
            throw new RegraNegocioException("não é possível excluir o próprio usuário");
        }
        Usuario usuario = usuarios.findById(usuarioId)
                .orElseThrow(() -> new NaoEncontradoException("usuário não encontrado"));

        if (usuario.getPerfil() == Perfil.ADMIN) {
            protegerUltimoAdmin(usuario);
        }

        sessoes.deleteByUsuarioId(usuarioId);
        auditorias.limparUsuario(usuarioId);
        usuario.getObras().clear();
        usuarios.save(usuario);
        usuarios.delete(usuario);
        usuarios.flush();
    }

    private void protegerUltimoAdmin(Usuario usuario) {
        long adminsAtivos = usuarios.findByPerfilAndStatus(Perfil.ADMIN, StatusUsuario.ATIVO).size();
        if (adminsAtivos <= 1) {
            throw new RegraNegocioException("deve existir ao menos um ADMIN ativo");
        }
    }

    @Transactional
    public void trocarSenha(Long usuarioId, String senhaAtual, String novaSenha) {
        trocarSenha(usuarioId, senhaAtual, novaSenha, novaSenha);
    }

    @Transactional
    public void trocarSenha(Long usuarioId, String senhaAtual, String novaSenha, String confirmacao) {
        Usuario usuario = usuarios.findById(usuarioId)
                .orElseThrow(() -> new NaoEncontradoException("usuário não encontrado"));

        boolean primeiroAcesso = usuario.isDeveTrocarSenha();
        if (!primeiroAcesso && (senhaAtual == null || !encoder.matches(senhaAtual, usuario.getSenhaHash()))) {
            throw new RegraNegocioException("senha atual incorreta");
        }
        validarPolitica(novaSenha);
        if (confirmacao == null || !confirmacao.equals(novaSenha)) {
            throw new RegraNegocioException("a confirmação da senha não confere");
        }

        usuario.setSenhaHash(encoder.encode(novaSenha));
        usuario.setDeveTrocarSenha(false);
        usuarios.save(usuario);
    }

    private void validarPolitica(String senha) {
        if (senha == null || senha.length() < senhaMinima) {
            throw new RegraNegocioException("a senha deve ter ao menos " + senhaMinima + " caracteres");
        }
        boolean letra = senha.chars().anyMatch(Character::isLetter);
        boolean digito = senha.chars().anyMatch(Character::isDigit);
        if (!letra || !digito) {
            throw new RegraNegocioException("a senha deve conter ao menos uma letra e um número");
        }
    }

    public void exigirPerfil(Sessao sessao, Perfil... permitidos) {
        boolean ok = Arrays.stream(permitidos).anyMatch(p -> p == sessao.perfil());
        if (!ok) {
            throw new AcessoNegadoException("perfil sem permissão para esta operação");
        }
    }

    /**
     * Exige uma permissão de tela. ADMIN passa sempre; usuários personalizados
     * passam quando têm a permissão. Perfis antigos continuam sujeitos às
     * verificações específicas de cada operação.
     */
    public void exigirPermissao(Sessao sessao, Permissao... permissoes) {
        if (sessao.isAdmin()) {
            return;
        }
        boolean ok = sessao.perfil() == Perfil.USUARIO
                && Arrays.stream(permissoes).anyMatch(sessao::temPermissao);
        if (!ok) {
            throw new AcessoNegadoException("perfil sem permissão para esta operação");
        }
    }

    /**
     * Exige uma permissão de tela ou um dos perfis antigos que já podiam
     * executar a ação. Assim, usuários personalizados usam as permissões
     * marcadas no cadastro e os perfis antigos mantêm o comportamento anterior.
     */
    public void exigirAcao(Sessao sessao, Permissao permissao, Perfil... permitidos) {
        if (sessao.isAdmin()) {
            return;
        }
        if (sessao.perfil() == Perfil.USUARIO && sessao.temPermissao(permissao)) {
            return;
        }
        if (Arrays.stream(permitidos).anyMatch(p -> p == sessao.perfil())) {
            return;
        }
        throw new AcessoNegadoException("perfil sem permissão para esta operação");
    }

    public void exigirObra(Sessao sessao, Long obraId) {
        if (obraId == null || !sessao.temObra(obraId)) {
            throw new AcessoNegadoException("obra não liberada para o usuário");
        }
    }

    public static String senhaTemporaria() {
        int numero = SORTEIO.nextInt(90_000) + 10_000;
        return "Sgo" + numero;
    }

    @Transactional(readOnly = true)
    public boolean existeObra(Long obraId) {
        return obraId != null && obras.existsById(obraId);
    }

    @Transactional(readOnly = true)
    public List<UsuarioView> listar(Sessao sessao) {
        return listar(sessao, null);
    }

    @Transactional(readOnly = true)
    public List<UsuarioView> listar(Sessao sessao, Long obraId) {
        exigirPerfil(sessao, Perfil.ADMIN);
        return usuarios.findAll().stream()
                .filter(usuario -> obraId == null
                        || usuario.getPerfil() == Perfil.ADMIN
                        || usuario.getObras().stream()
                                .anyMatch(obra -> obra.getId().equals(obraId)))
                .sorted(Comparator.comparing(Usuario::getId))
                .map(this::view)
                .toList();
    }

    private UsuarioView view(Usuario usuario) {
        Set<Long> ids = new HashSet<>();
        usuario.getObras().stream()
                .filter(obra -> obra.getStatus() == StatusObra.ATIVA)
                .forEach(obra -> ids.add(obra.getId()));
        return new UsuarioView(usuario.getId(), usuario.getNome(), usuario.getEmail(),
                usuario.getPerfil(), usuario.getStatus(), usuario.isDeveTrocarSenha(), ids,
                permissoesEfetivas(usuario), usuario.getCriadoEm());
    }
}
