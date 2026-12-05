package br.ueg.sgo.repository;

import br.ueg.sgo.model.SessaoAtiva;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;

public interface SessaoAtivaRepository extends JpaRepository<SessaoAtiva, String> {

    Optional<SessaoAtiva> findByToken(String token);

    void deleteByToken(String token);

    void deleteByExpiraEmBefore(LocalDateTime limite);

    void deleteByUsuarioId(Long usuarioId);
}
