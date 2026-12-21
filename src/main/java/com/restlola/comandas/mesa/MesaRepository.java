package com.restlola.comandas.mesa;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface MesaRepository extends JpaRepository<Mesa, Integer> {
    List<Mesa> findByZonaOrderByNumeroAsc(String zona);
}