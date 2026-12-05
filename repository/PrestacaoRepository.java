package br.ueg.sgo.repository;

import br.ueg.sgo.model.Prestacao;
import br.ueg.sgo.model.StatusPrestacao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PrestacaoRepository extends JpaRepository<Prestacao, Long> {
    List<Prestacao> findByObraIdAndStatus(Long obraId, StatusPrestacao status);
}
