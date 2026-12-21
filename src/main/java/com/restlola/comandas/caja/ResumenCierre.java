package com.restlola.comandas.caja;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Todo lo que se necesita para cerrar la caja de un día. */
@Getter
@AllArgsConstructor
public class ResumenCierre {

    private LocalDate fecha;
    private boolean hoy;
    private long cuentas;
    private BigDecimal totalVendido;
    private BigDecimal ventasEfectivo;
    private BigDecimal ventasYape;
    private BigDecimal ventasPlin;
    private BigDecimal ventasTarjeta;
    private List<Gasto> gastos;
    private BigDecimal totalGastos;
    /** El cierre guardado de ese día, o null si todavía no se cerró. */
    private CierreCaja cierre;

    public BigDecimal getVentasDigitales() {
        return ventasYape.add(ventasPlin).add(ventasTarjeta);
    }

    /** Efectivo que debería haber sin contar el fondo inicial: ventas en efectivo - gastos. */
    public BigDecimal getEfectivoNeto() {
        return ventasEfectivo.subtract(totalGastos);
    }
}
