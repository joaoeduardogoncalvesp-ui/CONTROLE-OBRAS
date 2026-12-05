package br.ueg.sgo.repository;

import br.ueg.sgo.model.PedidoOrcamento;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PedidoRepository extends JpaRepository<PedidoOrcamento, Long> {
}
