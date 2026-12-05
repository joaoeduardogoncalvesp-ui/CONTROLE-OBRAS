package br.ueg.sgo;

import br.ueg.sgo.config.Sessao;
import br.ueg.sgo.model.Obra;
import br.ueg.sgo.model.Usuario;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.StatusUsuario;
import br.ueg.sgo.exception.AcessoNegadoException;
import br.ueg.sgo.exception.RegraNegocioException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AcessoTest extends TesteBase {

    @Test
    @DisplayName("CT-IMP-01 - login com credenciais válidas devolve a sessão")
    void loginValido() {
        Obra obra = obra("Obra A");
        usuario(Perfil.GESTOR, obra);

        Sessao sessao = acesso.login("gestor@sgo.test", SENHA);

        assertThat(sessao.perfil()).isEqualTo(Perfil.GESTOR);
        assertThat(sessao.obras()).containsExactly(obra.getId());
    }

    @Test
    @DisplayName("CT-IMP-02 - login com senha errada é recusado")
    void loginSenhaErrada() {
        usuario(Perfil.ADMIN);

        assertThatThrownBy(() -> acesso.login("admin@sgo.test", "errada"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("e-mail ou senha");
    }

    @Test
    @DisplayName("CT-IMP-03 - usuário inativo não autentica")
    void loginUsuarioInativo() {
        Usuario usuario = usuario(Perfil.ADMIN);
        usuario.setStatus(StatusUsuario.INATIVO);
        usuarios.save(usuario);

        assertThatThrownBy(() -> acesso.login("admin@sgo.test", SENHA))
                .isInstanceOf(AcessoNegadoException.class)
                .hasMessageContaining("desativada");
    }

    @Test
    @DisplayName("CT-IMP-04 - troca de senha válida encerra o primeiro acesso")
    void trocaSenhaValida() {
        Usuario usuario = usuario(Perfil.GESTOR);
        usuario.setDeveTrocarSenha(true);
        usuarios.save(usuario);

        acesso.trocarSenha(usuario.getId(), null, "NovaSenha9");

        assertThat(acesso.login("gestor@sgo.test", "NovaSenha9")).isNotNull();
        assertThat(usuarios.findById(usuario.getId()).orElseThrow().isDeveTrocarSenha()).isFalse();
    }

    @Test
    @DisplayName("CT-IMP-05 - política de senha rejeita senha curta")
    void senhaCurta() {
        Usuario usuario = usuario(Perfil.GESTOR);

        assertThatThrownBy(() -> acesso.trocarSenha(usuario.getId(), SENHA, "Ab1"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("8 caracteres");
    }

    @Test
    @DisplayName("CT-IMP-06 - política de senha rejeita senha sem número")
    void senhaSemNumero() {
        Usuario usuario = usuario(Perfil.GESTOR);

        assertThatThrownBy(() -> acesso.trocarSenha(usuario.getId(), SENHA, "SomenteLetras"))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("letra e um número");
    }

    @Test
    @DisplayName("CT-IMP-07 - último ADMIN ativo não pode ser desativado")
    void ultimoAdminProtegido() {
        Sessao admin = admin();

        assertThatThrownBy(() -> acesso.desativar(admin, admin.usuarioId()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("ao menos um ADMIN");
    }

    @Test
    @DisplayName("CT-IMP-08 - ADMIN pode desativar outro ADMIN quando há mais de um")
    void adminDesativaOutroAdmin() {
        Sessao admin = admin();
        Usuario segundo = usuario(Perfil.ADMIN, "admin2@sgo.test");

        acesso.desativar(admin, segundo.getId());

        assertThat(usuarios.findById(segundo.getId()).orElseThrow().getStatus())
                .isEqualTo(StatusUsuario.INATIVO);
    }

    @Test
    @DisplayName("CT-IMP-104 - ADMIN pode excluir usuário, mas não a si mesmo")
    void excluirUsuario() {
        Sessao admin = admin();
        Usuario gestor = usuario(Perfil.GESTOR, "excluir@sgo.test");

        acesso.excluirUsuario(admin, gestor.getId());

        assertThat(usuarios.findById(gestor.getId())).isEmpty();
        assertThatThrownBy(() -> acesso.excluirUsuario(admin, admin.usuarioId()))
                .isInstanceOf(RegraNegocioException.class)
                .hasMessageContaining("próprio");
    }

    @Test
    @DisplayName("CT-IMP-09 - GESTOR não cria usuário")
    void gestorNaoCriaUsuario() {
        Sessao gestor = gestor(obra("Obra A"));

        assertThatThrownBy(() -> acesso.criarUsuario(gestor, "X", "x@sgo.test", Perfil.GESTOR, Set.of()))
                .isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    @DisplayName("CT-IMP-10 - usuário criado nasce com senha temporária e troca obrigatória")
    void usuarioCriadoComSenhaTemporaria() {
        Sessao admin = admin();
        Obra obra = obra("Obra A");

        String temporaria = acesso.criarUsuario(admin, "Novo Gestor", "novo@sgo.test", Perfil.GESTOR,
                ids(obra));

        assertThat(temporaria).hasSize(8);
        assertThat(acesso.login("novo@sgo.test", temporaria)).isNotNull();
        assertThat(usuarios.findByEmailIgnoreCase("novo@sgo.test").orElseThrow().isDeveTrocarSenha()).isTrue();
    }

    @Test
    @DisplayName("CT-IMP-11 - escopo por obra barra acesso a obra não liberada")
    void escopoPorObra() {
        Obra a = obra("Obra A");
        Obra b = obra("Obra B");
        Sessao gestorA = gestor(a);

        assertThat(gestorA.temObra(a.getId())).isTrue();
        assertThat(gestorA.temObra(b.getId())).isFalse();
        assertThatThrownBy(() -> acesso.exigirObra(gestorA, b.getId()))
                .isInstanceOf(AcessoNegadoException.class)
                .hasMessageContaining("obra não liberada");
    }

    @Test
    @DisplayName("CT-IMP-12 - ADMIN enxerga todas as obras")
    void adminEnxergaTodasAsObras() {
        Obra a = obra("Obra A");
        Obra b = obra("Obra B");
        Sessao admin = admin();

        assertThat(admin.temObra(a.getId())).isTrue();
        assertThat(admin.temObra(b.getId())).isTrue();
    }
}
