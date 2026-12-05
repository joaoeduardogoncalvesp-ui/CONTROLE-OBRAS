package br.ueg.sgo.repository;

import br.ueg.sgo.model.OrdemCompra;
import br.ueg.sgo.model.StatusOrdem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OrdemRepository extends JpaRepository<OrdemCompra, Long> {

    boolean existsByLocacao_IdAndStatusNot(Long locacaoId, StatusOrdem status);
    Optional<OrdemCompra> findByPedidoId(Long pedidoId);
}
