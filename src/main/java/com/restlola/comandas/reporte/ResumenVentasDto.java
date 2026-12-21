package com.restlola.comandas.reporte;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
public class ResumenVentasDto {

    private Long cantidadPedidos;
    private BigDecimal totalVendido;
    private BigDecimal totalEfectivo;
    private BigDecimal totalYape;
    private BigDecimal totalPlin;
    private BigDecimal totalTarjeta;
}