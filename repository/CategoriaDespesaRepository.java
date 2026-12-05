package br.ueg.sgo.repository;

import br.ueg.sgo.model.CategoriaDespesaCadastro;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CategoriaDespesaRepository extends JpaRepository<CategoriaDespesaCadastro, Long> {

    List<CategoriaDespesaCadastro> findAllByOrderByNomeAsc();

    Optional<CategoriaDespesaCadastro> findByNomeIgnoreCase(String nome);
}
