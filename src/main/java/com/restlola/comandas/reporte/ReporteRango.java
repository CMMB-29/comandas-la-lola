package com.restlola.comandas.reporte;

import com.restlola.comandas.caja.Gasto;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

/** Reporte de ventas de un rango de fechas (un día, una semana, un mes...). */
@Getter
@AllArgsConstructor
public class ReporteRango {

    private LocalDate desde;
    private LocalDate hasta;
    private long cuentas;
    private BigDecimal totalVendido;
    private BigDecimal efectivo;
    private BigDecimal yape;
    private BigDecimal plin;
    private BigDecimal tarjeta;
    private List<VentaDia> porDia;
    private List<ProductoVendidoDto> masVendidos;
    private List<PlatosDiaSemana> porDiaSemana;
    private List<Gasto> gastos;
    private BigDecimal totalGastos;

    public long getDias() {
        return ChronoUnit.DAYS.between(desde, hasta) + 1;
    }

    public BigDecimal getTicketPromedio() {
        return cuentas == 0 ? BigDecimal.ZERO
                : totalVendido.divide(BigDecimal.valueOf(cuentas), 2, RoundingMode.HALF_UP);
    }

    /** Lo vendido menos los gastos registrados en caja. */
    public BigDecimal getNeto() {
        return totalVendido.subtract(totalGastos);
    }

    /** Promedio vendido por día con ventas. */
    public BigDecimal getPromedioDiario() {
        long conVentas = porDia.stream().filter(d -> d.getCuentas() > 0).count();
        return conVentas == 0 ? BigDecimal.ZERO
                : totalVendido.divide(BigDecimal.valueOf(conVentas), 2, RoundingMode.HALF_UP);
    }

    /** El día que más se vendió, o null si no hubo ventas. */
    public VentaDia getMejorDia() {
        return porDia.stream()
                .filter(d -> d.getCuentas() > 0)
                .max(Comparator.comparing(VentaDia::getTotal))
                .orElse(null);
    }

    /** El mayor total diario, para dibujar las barras. */
    public BigDecimal getMaximoDiario() {
        return porDia.stream().map(VentaDia::getTotal).max(Comparator.naturalOrder()).orElse(BigDecimal.ZERO);
    }
}
