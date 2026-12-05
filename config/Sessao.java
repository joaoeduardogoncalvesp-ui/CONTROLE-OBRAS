package br.ueg.sgo.config;

import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.Permissao;

import java.util.Set;

public record Sessao(long usuarioId, String nome, Perfil perfil, Set<Long> obras,
                     Set<Permissao> permissoes, Long obraAtual, boolean deveTrocarSenha) {

    public boolean isAdmin() {
        return perfil == Perfil.ADMIN;
    }

    public boolean temPermissao(Permissao permissao) {
        return isAdmin() || (permissoes != null && permissoes.contains(permissao));
    }

    public boolean temObra(long obraId) {
        return isAdmin() || obras.contains(obraId);
    }

    public boolean podeVerPix() {
        return isAdmin() || perfil == Perfil.FINANCEIRO
                || (perfil == Perfil.USUARIO && temPermissao(Permissao.PAGAMENTOS));
    }
}
