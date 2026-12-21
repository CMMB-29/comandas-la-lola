package com.restlola.comandas.pedido;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Un día con pedidos para llevar sin cobrar, para filtrar en el mapa de mesas.
 * fecha = "2026-11-11" (para filtrar), etiqueta = "Hoy", "Ayer" o "lun 9 nov".
 */
@Getter
@AllArgsConstructor
public class DiaLlevar {
    private final String fecha;
    private final String etiqueta;
    private final int cantidad;
    private final boolean hoy;
}
