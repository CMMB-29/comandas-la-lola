package com.restlola.comandas.pedido;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PedidoWebRepository extends JpaRepository<PedidoWeb, Integer> {

    List<PedidoWeb> findByEstadoOrderByIdAsc(String estado);

    Optional<PedidoWeb> findByCodigo(String codigo);

    boolean existsByCodigo(String codigo);

    long countByEstado(String estado);

    long countByIpAndCreadoEnAfter(String ip, LocalDateTime desde);
}
