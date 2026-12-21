package com.restlola.comandas.catalogo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProductoRepository extends JpaRepository<Producto, Integer> {

    List<Producto> findByCategoriaIdAndActivoTrue(Integer categoriaId);

    List<Producto> findByDisponibleTrueAndActivoTrue();

    long countByDisponibleTrueAndActivoTrue();

    boolean existsByCategoriaIdAndNombreIgnoreCase(Integer categoriaId, String nombre);

    /** ¿Algún plato usa las porciones de este? */
    boolean existsByStockDeId(Integer productoId);

    @Query("select coalesce(max(p.orden), 0) from Producto p where p.categoria.id = :categoriaId")
    int maxOrden(@Param("categoriaId") Integer categoriaId);

    // Trae los productos junto con su categoría en una sola consulta
    @Query("select p from Producto p join fetch p.categoria c where p.activo = true order by c.orden, p.orden")
    List<Producto> findActivosConCategoria();

    @Query("select p.stock from Producto p where p.id = :id")
    Integer stockActual(@Param("id") Integer id);

    /**
     * Descuenta porciones solo si alcanzan (lo hace la BD en un paso, así dos mozos
     * no pueden vender la última porción a la vez). Devuelve 1 si se descontó, 0 si no alcanzó.
     */
    @Modifying
    @Query("update Producto p set p.stock = p.stock - :n where p.id = :id and p.stock is not null and p.stock >= :n")
    int descontarStock(@Param("id") Integer id, @Param("n") int n);

    @Modifying
    @Query("update Producto p set p.stock = p.stock + :n where p.id = :id and p.stock is not null")
    int devolverStock(@Param("id") Integer id, @Param("n") int n);
}
