package com.restlola.comandas.catalogo;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CarneRepository extends JpaRepository<Carne, Integer> {

    List<Carne> findByActivoTrueOrderByIdAsc();

    List<Carne> findByDisponibleTrueAndActivoTrueOrderByIdAsc();

    boolean existsByNombreIgnoreCase(String nombre);
}
