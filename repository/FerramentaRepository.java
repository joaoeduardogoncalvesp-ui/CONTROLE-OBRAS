package br.ueg.sgo.repository;

import br.ueg.sgo.model.Ferramenta;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface FerramentaRepository extends JpaRepository<Ferramenta, Long> {
    Optional<Ferramenta> findByNomeIgnoreCase(String nome);
}
