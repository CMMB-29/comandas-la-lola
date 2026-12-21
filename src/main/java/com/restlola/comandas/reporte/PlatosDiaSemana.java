package com.restlola.comandas.reporte;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

/** Los platos que más salen un día de la semana (todos los lunes del rango, todos los martes...). */
@Getter
@AllArgsConstructor
public class PlatosDiaSemana {

    private String dia;
    /** Cuántos de esos días hubo ventas en el rango. */
    private int veces;
    private List<ProductoVendidoDto> top;
}
