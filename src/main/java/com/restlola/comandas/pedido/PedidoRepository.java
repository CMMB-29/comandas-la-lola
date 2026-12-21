package com.restlola.comandas.pedido;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PedidoRepository extends JpaRepository<Pedido, Integer> {

    List<Pedido> findByEstado(EstadoPedido estado);

    Optional<Pedido> findFirstByMesaIdAndEstado(Integer mesaId, EstadoPedido estado);

    /** Un pedido con su mesa y su mozo ya cargados. */
    @Query("select p from Pedido p left join fetch p.mesa join fetch p.usuario where p.id = :id")
    Optional<Pedido> findCompleto(@Param("id") Integer id);

    @Query("select p from Pedido p left join fetch p.mesa join fetch p.usuario where p.estado = :estado order by p.id")
    List<Pedido> findConMesaPorEstado(@Param("estado") EstadoPedido estado);

    @Query("""
            select p from Pedido p left join fetch p.mesa join fetch p.usuario
            where p.estado = :estado and p.cerradoEn between :inicio and :fin
            order by p.cerradoEn desc""")
    List<Pedido> findCerradosEntre(@Param("estado") EstadoPedido estado,
                                   @Param("inicio") LocalDateTime inicio,
                                   @Param("fin") LocalDateTime fin);

    /** Para reportes por rango: [0] cerradoEn, [1] total de cada pedido cobrado. */
    @Query("""
            select p.cerradoEn, p.total from Pedido p
            where p.estado = :estado and p.cerradoEn between :inicio and :fin""")
    List<Object[]> cerradosEntre(@Param("estado") EstadoPedido estado,
                                 @Param("inicio") LocalDateTime inicio,
                                 @Param("fin") LocalDateTime fin);

    /** Pedidos abiertos sin nada pedido ni pagado, creados antes de cierta hora (para limpiarlos). */
    @Query("""
            select p from Pedido p left join fetch p.mesa
            where p.estado = :estado and p.creadoEn < :antes
              and not exists (select d.id from PedidoDetalle d where d.pedido = p)
              and not exists (select pg.id from Pago pg where pg.pedido = p)""")
    List<Pedido> findVaciosAntesDe(@Param("estado") EstadoPedido estado, @Param("antes") LocalDateTime antes);

    /** Pedidos abiertos donde se anuló todo (sin pagos), y la última línea es de antes de cierta hora. */
    @Query("""
            select p from Pedido p left join fetch p.mesa
            where p.estado = :estado
              and exists (select d.id from PedidoDetalle d where d.pedido = p)
              and not exists (select d.id from PedidoDetalle d where d.pedido = p
                              and (d.estado <> :anulado or d.creadoEn >= :antes))
              and not exists (select pg.id from Pago pg where pg.pedido = p)""")
    List<Pedido> findTodoAnuladoAntesDe(@Param("estado") EstadoPedido estado,
                                        @Param("anulado") EstadoDetalle anulado,
                                        @Param("antes") LocalDateTime antes);

    /** [0] = cantidad de pedidos, [1] = suma de totales */
    @Query("""
            select count(p), coalesce(sum(p.total), 0) from Pedido p
            where p.estado = :estado and p.cerradoEn between :inicio and :fin""")
    List<Object[]> resumenEntre(@Param("estado") EstadoPedido estado,
                                @Param("inicio") LocalDateTime inicio,
                                @Param("fin") LocalDateTime fin);
}
