package com.restlola.comandas.catalogo;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PresaRepository extends JpaRepository<Presa, Integer> {

    List<Presa> findByActivoTrueOrderByIdAsc();
}
