package br.ueg.sgo.repository;

import br.ueg.sgo.model.Auditoria;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface AuditoriaRepository extends JpaRepository<Auditoria, Long> {
    List<Auditoria> findByEntidadeAndEntidadeId(String entidade, Long entidadeId);

    @Modifying
    @Query("update Auditoria a set a.usuarioId = null where a.usuarioId = :usuarioId")
    int limparUsuario(@Param("usuarioId") Long usuarioId);
}
