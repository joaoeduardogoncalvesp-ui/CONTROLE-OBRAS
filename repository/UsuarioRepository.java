package br.ueg.sgo.repository;

import br.ueg.sgo.model.Usuario;
import br.ueg.sgo.model.Perfil;
import br.ueg.sgo.model.StatusUsuario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {
    Optional<Usuario> findByEmailIgnoreCase(String email);
    List<Usuario> findByPerfilAndStatus(Perfil perfil, StatusUsuario status);
    List<Usuario> findByObras_Id(Long obraId);
}
