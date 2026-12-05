package br.ueg.sgo.repository;

import br.ueg.sgo.model.OrigemGasto;

import br.ueg.sgo.model.Gasto;
import br.ueg.sgo.model.CategoriaGasto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface GastoRepository extends JpaRepository<Gasto, Long> {

    boolean existsByOrigemTipoAndOrigemId(br.ueg.sgo.model.OrigemGasto tipo, Long origemId);

    Optional<Gasto> findFirstByOrigemTipoAndOrigemId(OrigemGasto origemTipo, Long origemId);

    List<Gasto> findByOrigemTipoAndOrigemId(OrigemGasto origemTipo, Long origemId);

    @Query("""
            select g from Gasto g
             where (cast(:obraId as long) is null or g.obra.id = :obraId)
               and (cast(:categoria as string) is null or g.categoria = :categoria)
               and (cast(:inicio as date) is null or g.data >= :inicio)
               and (cast(:fim as date) is null or g.data <= :fim)
             order by g.data desc, g.id desc
            """)
    List<Gasto> buscar(@Param("obraId") Long obraId,
                       @Param("categoria") CategoriaGasto categoria,
                       @Param("inicio") LocalDate inicio,
                       @Param("fim") LocalDate fim);

    @Query("""
            select coalesce(sum(g.valor), 0) from Gasto g
             where (cast(:obraId as long) is null or g.obra.id = :obraId)
               and (cast(:categoria as string) is null or g.categoria = :categoria)
               and (cast(:inicio as date) is null or g.data >= :inicio)
               and (cast(:fim as date) is null or g.data <= :fim)
            """)
    BigDecimal total(@Param("obraId") Long obraId,
                     @Param("categoria") CategoriaGasto categoria,
                     @Param("inicio") LocalDate inicio,
                     @Param("fim") LocalDate fim);
}
