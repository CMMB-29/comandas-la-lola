package com.restlola.comandas.catalogo;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AcompanamientoRepository extends JpaRepository<Acompanamiento, Integer> {

    List<Acompanamiento> findByTipoAndActivoTrueOrderByNombreAsc(TipoAcompanamiento tipo);
}
