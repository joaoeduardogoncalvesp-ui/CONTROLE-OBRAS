package br.ueg.sgo.config;

import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Usuario;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.StatusUsuario;
import br.ueg.sgo.repository.ObraRepository;
import br.ueg.sgo.repository.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Cria a obra e os usuários de demonstração no primeiro start (banco vazio).
 * Em produção, troque as senhas e desative os usuários de exemplo.
 */
@Component
public class DadosIniciais implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DadosIniciais.class);

    private final UsuarioRepository usuarios;
    private final ObraRepository obras;
    private final PasswordEncoder encoder;
    private final int porta;

    public DadosIniciais(UsuarioRepository usuarios, ObraRepository obras, PasswordEncoder encoder,
                         @Value("${server.port:8080}") int porta) {
        this.usuarios = usuarios;
        this.obras = obras;
        this.encoder = encoder;
        this.porta = porta;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (usuarios.count() > 0) {
            return;
        }

        Obra obra = obras.save(new Obra("Obra Demonstração", "Av. Universitária, 100 - Anápolis/GO"));

        criar("Administrador", "admin@sgo.test", "Admin123", Perfil.ADMIN, obra);

        log.info("""

                ============================================================
                 SGO pronto para uso
                 Acesse http://localhost:{}
                 admin@sgo.test / Admin123      (ADMIN)
                 Os demais usuários são cadastrados na tela Usuários, com as
                 permissões de tela escolhidas pelo administrador.
                ============================================================
                """, porta);
    }

    private void criar(String nome, String email, String senha, Perfil perfil, Obra obra) {
        Usuario usuario = new Usuario(nome, email, encoder.encode(senha), perfil);
        usuario.setStatus(StatusUsuario.ATIVO);
        usuario.setDeveTrocarSenha(false);
        usuario.getObras().add(obra);
        usuarios.save(usuario);
    }
}
