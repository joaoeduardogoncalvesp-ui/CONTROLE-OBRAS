package br.ueg.sgo.repository;

import br.ueg.sgo.model.Pagamento;
import br.ueg.sgo.model.StatusPagamento;
import br.ueg.sgo.model.TipoPagamento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PagamentoRepository extends JpaRepository<Pagamento, Long> {

    Optional<Pagamento> findByOrigemTipoAndOrigemId(String origemTipo, Long origemId);

    /**
     * Transição atômica PENDENTE -> PAGO. Retorna 0 quando o pagamento já estava pago,
     * o que impede pagamento duplo em caso de requisições concorrentes.
     */
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Pagamento p
               set p.status = br.ueg.sgo.model.StatusPagamento.PAGO,
                   p.pagoEm = :agora
             where p.id = :id
               and p.status = br.ueg.sgo.model.StatusPagamento.PENDENTE
            """)
    int marcarPago(@Param("id") Long id, @Param("agora") java.time.LocalDateTime agora);

    @Query("""
            select p from Pagamento p
             where (cast(:tipo as string) is null or p.tipo = :tipo)
               and (cast(:status as string) is null or p.status = :status)
               and (cast(:obraId as long) is null or p.obra.id = :obraId)
               and (cast(:inicio as timestamp) is null or p.criadoEm >= :inicio)
               and (cast(:fim as timestamp) is null or p.criadoEm < :fim)
             order by p.id desc
            """)
    List<Pagamento> buscar(@Param("tipo") TipoPagamento tipo,
                           @Param("status") StatusPagamento status,
                           @Param("obraId") Long obraId,
                           @Param("inicio") java.time.LocalDateTime inicio,
                           @Param("fim") java.time.LocalDateTime fim);
}
