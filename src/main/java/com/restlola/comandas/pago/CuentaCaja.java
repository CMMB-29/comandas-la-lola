package com.restlola.comandas.pago;

import com.restlola.comandas.pedido.Pedido;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;

/** Un pedido visto desde la caja: cuánto es, cuánto pagaron y cuánto falta. */
@Getter
@AllArgsConstructor
public class CuentaCaja {

    private Pedido pedido;
    private String etiqueta;
    private BigDecimal total;
    private BigDecimal pagado;
    private BigDecimal saldo;
}
