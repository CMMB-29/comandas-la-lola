package com.restlola.comandas.caja;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface CierreCajaRepository extends JpaRepository<CierreCaja, Integer> {

    @Query("select c from CierreCaja c join fetch c.usuario where c.fecha = :fecha")
    Optional<CierreCaja> findDelDia(@Param("fecha") LocalDate fecha);

    @Query("select c from CierreCaja c join fetch c.usuario where c.fecha between :desde and :hasta order by c.fecha desc")
    List<CierreCaja> findEntre(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);
}
