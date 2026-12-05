package br.ueg.sgo.repository;

import br.ueg.sgo.model.Sequencia;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface SequenciaRepository extends JpaRepository<Sequencia, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Sequencia s where s.nome = :nome")
    Optional<Sequencia> travar(@Param("nome") String nome);
}
