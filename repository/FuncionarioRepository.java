package br.ueg.sgo.repository;

import br.ueg.sgo.model.Funcionario;
import br.ueg.sgo.model.StatusUsuario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface FuncionarioRepository extends JpaRepository<Funcionario, Long> {
    List<Funcionario> findByObraIdAndStatusOrderByIdAsc(Long obraId, StatusUsuario status);
    List<Funcionario> findByObraIdOrderByIdAsc(Long obraId);
    Optional<Funcionario> findByCpf(String cpf);
}
