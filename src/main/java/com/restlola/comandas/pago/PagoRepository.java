package com.restlola.comandas.pago;

import com.restlola.comandas.pedido.EstadoPedido;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface PagoRepository extends JpaRepository<Pago, Integer> {

    List<Pago> findByPedidoId(Integer pedidoId);

    boolean existsByPedidoId(Integer pedidoId);

    @Query("select coalesce(sum(p.monto), 0) from Pago p where p.pedido.id = :pedidoId")
    BigDecimal sumarPagado(@Param("pedidoId") Integer pedidoId);

    /** Lo ya pagado de cada pedido abierto (cuenta dividida): [0] id del pedido, [1] suma. */
    @Query("select p.pedido.id, sum(p.monto) from Pago p where p.pedido.estado = :estado group by p.pedido.id")
    List<Object[]> pagadoPorPedido(@Param("estado") EstadoPedido estado);

    /** Para reportes por rango: [0] cerradoEn del pedido, [1] método, [2] monto. */
    @Query("""
            select p.pedido.cerradoEn, p.metodo, p.monto from Pago p
            where p.pedido.estado = :pagado and p.pedido.cerradoEn between :inicio and :fin""")
    List<Object[]> pagosEntre(@Param("pagado") EstadoPedido pagado,
                              @Param("inicio") LocalDateTime inicio,
                              @Param("fin") LocalDateTime fin);

    /** [0] método de pago, [1] suma cobrada */
    @Query("""
            select p.metodo, sum(p.monto) from Pago p
            where p.pedido.estado = :pagado and p.pedido.cerradoEn between :inicio and :fin
            group by p.metodo""")
    List<Object[]> totalesPorMetodo(@Param("pagado") EstadoPedido pagado,
                                    @Param("inicio") LocalDateTime inicio,
                                    @Param("fin") LocalDateTime fin);
}
