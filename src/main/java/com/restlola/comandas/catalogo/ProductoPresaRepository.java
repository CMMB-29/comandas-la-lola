package com.restlola.comandas.catalogo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductoPresaRepository extends JpaRepository<ProductoPresa, Integer> {

    @Query("select pp from ProductoPresa pp join fetch pp.presa pr where pr.activo = true order by pp.producto.id, pr.id")
    List<ProductoPresa> findTodasConPresa();

    @Query("select pp from ProductoPresa pp where pp.producto.id = :productoId and pp.presa.id = :presaId")
    Optional<ProductoPresa> buscar(@Param("productoId") Integer productoId, @Param("presaId") Integer presaId);

    @Query("select pp.stock from ProductoPresa pp where pp.producto.id = :productoId and pp.presa.id = :presaId")
    Integer stockActual(@Param("productoId") Integer productoId, @Param("presaId") Integer presaId);

    /** Descuenta presas solo si alcanzan. Devuelve 1 si se descontó, 0 si no alcanzó. */
    @Modifying
    @Query("""
            update ProductoPresa pp set pp.stock = pp.stock - :n
            where pp.producto.id = :productoId and pp.presa.id = :presaId
              and pp.stock is not null and pp.stock >= :n""")
    int descontar(@Param("productoId") Integer productoId, @Param("presaId") Integer presaId, @Param("n") int n);

    @Modifying
    @Query("""
            update ProductoPresa pp set pp.stock = pp.stock + :n
            where pp.producto.id = :productoId and pp.presa.id = :presaId and pp.stock is not null""")
    int devolver(@Param("productoId") Integer productoId, @Param("presaId") Integer presaId, @Param("n") int n);

    /** Nuevo día: todas las presas vuelven a "sin límite". */
    @Modifying
    @Query("update ProductoPresa pp set pp.stock = null")
    int limpiarTodo();
}
