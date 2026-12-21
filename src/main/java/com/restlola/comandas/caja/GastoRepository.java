package com.restlola.comandas.caja;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface GastoRepository extends JpaRepository<Gasto, Integer> {

    @Query("select g from Gasto g join fetch g.usuario where g.fecha = :fecha order by g.id")
    List<Gasto> findDelDia(@Param("fecha") LocalDate fecha);

    @Query("select g from Gasto g join fetch g.usuario where g.fecha between :desde and :hasta order by g.fecha, g.id")
    List<Gasto> findEntre(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);

    @Query("select coalesce(sum(g.monto), 0) from Gasto g where g.fecha = :fecha")
    BigDecimal sumarDelDia(@Param("fecha") LocalDate fecha);
}
