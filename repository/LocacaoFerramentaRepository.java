package br.ueg.sgo.repository;

import br.ueg.sgo.model.LocacaoFerramenta;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LocacaoFerramentaRepository extends JpaRepository<LocacaoFerramenta, Long> {

    List<LocacaoFerramenta> findByObraIdOrderByDataInicioDescIdDesc(Long obraId);

    Optional<LocacaoFerramenta> findByLocacaoAnteriorId(Long locacaoAnteriorId);
}
