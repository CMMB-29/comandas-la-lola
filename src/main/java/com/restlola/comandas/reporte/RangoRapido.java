package com.restlola.comandas.reporte;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDate;

/** Botón de rango rápido: Hoy, Ayer, Esta semana... */
@Getter
@AllArgsConstructor
public class RangoRapido {

    private String nombre;
    private LocalDate desde;
    private LocalDate hasta;
}
