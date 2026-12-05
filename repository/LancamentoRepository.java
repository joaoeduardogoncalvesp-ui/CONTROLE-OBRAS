package br.ueg.sgo.repository;

import br.ueg.sgo.model.PrestacaoLancamento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface LancamentoRepository extends JpaRepository<PrestacaoLancamento, Long> {

    @Query("select coalesce(max(l.numero), 0) from PrestacaoLancamento l where l.prestacao.id = :prestacaoId")
    int ultimoNumero(@Param("prestacaoId") Long prestacaoId);

    Optional<PrestacaoLancamento> findByPrestacaoIdAndNumero(Long prestacaoId, int numero);

    boolean existsByCategoriaNomeIgnoreCase(String categoriaNome);

    @Modifying
    @Query("update PrestacaoLancamento l set l.categoriaNome = :novo "
            + "where lower(l.categoriaNome) = lower(:antigo)")
    int renomearCategoria(@Param("antigo") String antigo, @Param("novo") String novo);
}
