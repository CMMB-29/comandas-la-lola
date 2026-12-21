package com.restlola.comandas.reporte;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
public class ProductoVendidoDto {

    private String productoNombre;
    private Long cantidadVendida;
    private BigDecimal subtotalGenerado;
}