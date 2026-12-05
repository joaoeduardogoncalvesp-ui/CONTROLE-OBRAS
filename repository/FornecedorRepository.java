package br.ueg.sgo.repository;

import br.ueg.sgo.model.Fornecedor;
import br.ueg.sgo.model.StatusUsuario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FornecedorRepository extends JpaRepository<Fornecedor, Long> {
    List<Fornecedor> findByStatusOrderByIdAsc(StatusUsuario status);
    List<Fornecedor> findAllByOrderByIdAsc();
    Optional<Fornecedor> findByDocumento(String documento);
}
