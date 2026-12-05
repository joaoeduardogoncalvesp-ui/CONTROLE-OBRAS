package br.ueg.sgo.repository;

import br.ueg.sgo.model.FerramentaObra;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FerramentaObraRepository extends JpaRepository<FerramentaObra, Long> {
    Optional<FerramentaObra> findByFerramentaIdAndObraId(Long ferramentaId, Long obraId);
    List<FerramentaObra> findByObraId(Long obraId);
    List<FerramentaObra> findByFerramentaId(Long ferramentaId);
}
