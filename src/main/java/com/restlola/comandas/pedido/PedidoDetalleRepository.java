package com.restlola.comandas.pedido;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public interface PedidoDetalleRepository extends JpaRepository<PedidoDetalle, Integer> {

    /** Todas las líneas de un pedido, con todo lo necesario para mostrarlas. */
    @Query("""
            select d from PedidoDetalle d
              join fetch d.producto p join fetch p.categoria
              left join fetch d.entrada
              left join fetch d.presa
              left join fetch d.presa2
              left join fetch d.carne
              left join fetch d.carne2
              left join fetch d.menestra
              left join fetch d.guarnicion
            where d.pedido.id = :pedidoId
            order by d.id""")
    List<PedidoDetalle> findDelPedido(@Param("pedidoId") Integer pedidoId);

    /** Lo pedido (sin lo anulado) de todos los pedidos abiertos: para ver cada mesa sin entrar. */
    @Query("""
            select d from PedidoDetalle d
              join fetch d.pedido pe
              join fetch d.producto p join fetch p.categoria
              left join fetch d.entrada
              left join fetch d.presa
              left join fetch d.presa2
              left join fetch d.carne
              left join fetch d.carne2
              left join fetch d.menestra
              left join fetch d.guarnicion
            where pe.estado = :estado
              and d.estado <> :anulado
            order by d.id""")
    List<PedidoDetalle> findAbiertasActivas(@Param("estado") EstadoPedido estado,
                                            @Param("anulado") EstadoDetalle anulado);

    /** Líneas que la cocina tiene que preparar (excluye bebidas y lo que no va a cocina). */
    @Query("""
            select d from PedidoDetalle d
              join fetch d.pedido pe left join fetch pe.mesa
              join fetch d.producto p join fetch p.categoria c
              left join fetch d.entrada
              left join fetch d.presa
              left join fetch d.presa2
              left join fetch d.carne
              left join fetch d.carne2
              left join fetch d.menestra
              left join fetch d.guarnicion
            where pe.estado <> :anulado
              and d.estado in :estados
              and c.vaACocina = true
            order by d.id""")
    List<PedidoDetalle> findParaCocina(@Param("anulado") EstadoPedido anulado,
                                       @Param("estados") List<EstadoDetalle> estados);

    /**
     * Pedidos abiertos que tienen algo pedido de verdad (líneas no anuladas) o algún pago.
     * Los vacíos o con todo anulado no ocupan la mesa ni salen en caja.
     */
    @Query("""
            select p.id from Pedido p
            where p.estado = :estado
              and (exists (select d.id from PedidoDetalle d where d.pedido = p and d.estado <> :anulado)
                   or exists (select pg.id from Pago pg where pg.pedido = p))""")
    List<Integer> idsConLineas(@Param("estado") EstadoPedido estado, @Param("anulado") EstadoDetalle anulado);

    @Query("select count(d) from PedidoDetalle d where d.pedido.id = :pedidoId and d.estado <> :anulado")
    long contarActivasDelPedido(@Param("pedidoId") Integer pedidoId, @Param("anulado") EstadoDetalle anulado);

    @Query("select count(d) from PedidoDetalle d where d.pedido.id = :pedidoId")
    long contarDelPedido(@Param("pedidoId") Integer pedidoId);

    @Query("""
            select coalesce(sum(d.precioUnitario * d.cantidad), 0) from PedidoDetalle d
            where d.pedido.id = :pedidoId and d.estado <> :anulado""")
    BigDecimal sumarTotal(@Param("pedidoId") Integer pedidoId,
                          @Param("anulado") EstadoDetalle anulado);

    /**
     * Para reportes por rango, una fila por línea cobrada:
     * [0] cerradoEn del pedido, [1] nombre, [2] tipo de línea, [3] código de categoría, [4] cantidad, [5] subtotal
     */
    @Query("""
            select pe.cerradoEn, p.nombre, d.tipoLinea, c.codigo, d.cantidad, d.precioUnitario * d.cantidad
            from PedidoDetalle d join d.pedido pe join d.producto p join p.categoria c
            where pe.estado = :pagado
              and pe.cerradoEn between :inicio and :fin
              and d.estado <> :anulado""")
    List<Object[]> lineasEntre(@Param("pagado") EstadoPedido pagado,
                               @Param("anulado") EstadoDetalle anulado,
                               @Param("inicio") LocalDateTime inicio,
                               @Param("fin") LocalDateTime fin);

    /** [0] nombre, [1] tipo de línea, [2] cantidad, [3] subtotal */
    @Query("""
            select d.producto.nombre, d.tipoLinea, sum(d.cantidad), sum(d.precioUnitario * d.cantidad)
            from PedidoDetalle d
            where d.pedido.estado = :pagado
              and d.pedido.cerradoEn between :inicio and :fin
              and d.estado <> :anulado
            group by d.producto.nombre, d.tipoLinea
            order by sum(d.cantidad) desc""")
    List<Object[]> masVendidos(@Param("pagado") EstadoPedido pagado,
                               @Param("anulado") EstadoDetalle anulado,
                               @Param("inicio") LocalDateTime inicio,
                               @Param("fin") LocalDateTime fin);
}
