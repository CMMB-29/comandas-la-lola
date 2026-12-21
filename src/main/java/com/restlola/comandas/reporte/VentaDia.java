package com.restlola.comandas.reporte;

import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Lo vendido en un día del rango. */
@Getter
public class VentaDia {

    private final LocalDate fecha;
    /** "Lunes", "Martes"... */
    private final String diaSemana;
    private final long cuentas;
    private final BigDecimal total;
    private final BigDecimal efectivo;
    /** Yape + Plin + tarjeta */
    private final BigDecimal digital;
    private final BigDecimal gastos;
    /** Plato (segundo o a la carta) más vendido del día, o null si no hubo ventas. */
    private final String platoTop;
    private final long platoTopCantidad;
    /** Todo lo vendido ese día, de más a menos (para el Excel). */
    private final List<ProductoVendidoDto> productos;

    public VentaDia(LocalDate fecha, String diaSemana, long cuentas, BigDecimal total, BigDecimal efectivo,
                    BigDecimal digital, BigDecimal gastos, String platoTop, long platoTopCantidad,
                    List<ProductoVendidoDto> productos) {
        this.fecha = fecha;
        this.diaSemana = diaSemana;
        this.cuentas = cuentas;
        this.total = total;
        this.efectivo = efectivo;
        this.digital = digital;
        this.gastos = gastos;
        this.platoTop = platoTop;
        this.platoTopCantidad = platoTopCantidad;
        this.productos = productos;
    }

    public BigDecimal getNeto() {
        return total.subtract(gastos);
    }
}
