package br.ueg.sgo.repository;

import br.ueg.sgo.model.Diaria;
import br.ueg.sgo.model.StatusDiaria;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface DiariaRepository extends JpaRepository<Diaria, Long> {
    List<Diaria> findByFuncionarioIdAndStatusAndDataBetweenOrderByDataAsc(
            Long funcionarioId, StatusDiaria status, LocalDate inicio, LocalDate fim);
    List<Diaria> findByFuncionarioIdAndStatusInAndDataBetweenOrderByDataAsc(
            Long funcionarioId, Collection<StatusDiaria> status, LocalDate inicio, LocalDate fim);
    List<Diaria> findByFuncionarioIdAndStatusOrderByDataAsc(Long funcionarioId, StatusDiaria status);
    List<Diaria> findByObraIdAndStatusOrderByFuncionarioIdAscDataAsc(Long obraId, StatusDiaria status);
    List<Diaria> findByObraIdAndStatusAndDataBetweenOrderByFuncionarioIdAscDataAsc(
            Long obraId, StatusDiaria status, LocalDate inicio, LocalDate fim);
    List<Diaria> findByObraIdAndStatusInAndDataBetweenOrderByFuncionarioIdAscDataAsc(
            Long obraId, Collection<StatusDiaria> status, LocalDate inicio, LocalDate fim);
    List<Diaria> findByPagamentoId(Long pagamentoId);
    List<Diaria> findByPagamentoIdOrderByDataAsc(Long pagamentoId);
    boolean existsByFuncionarioIdAndData(Long funcionarioId, LocalDate data);
    boolean existsByFuncionarioIdAndDataAndIdNot(Long funcionarioId, LocalDate data, Long id);

    @Query("""
            select sum(d.valor + d.adicional) from Diaria d
            where d.funcionario.id = :funcionarioId
              and d.status in :status
              and d.data between :inicio and :fim
            """)
    BigDecimal somarTotalPorFuncionario(@Param("funcionarioId") Long funcionarioId,
                                        @Param("status") Collection<StatusDiaria> status,
                                        @Param("inicio") LocalDate inicio,
                                        @Param("fim") LocalDate fim);

    @Query("""
            select sum(d.valor + d.adicional) from Diaria d
            where d.obra.id = :obraId
              and d.status in :status
              and d.data between :inicio and :fim
            """)
    BigDecimal somarTotalPorObra(@Param("obraId") Long obraId,
                                 @Param("status") Collection<StatusDiaria> status,
                                 @Param("inicio") LocalDate inicio,
                                 @Param("fim") LocalDate fim);
}
