package com.restlola.comandas.pedido;

import com.restlola.comandas.mesa.Mesa;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;

/** Una mesa en el mapa del mozo, con su pedido abierto si tiene. */
@Getter
@AllArgsConstructor
public class MesaVista {

    private Mesa mesa;
    private Integer pedidoId;   // null si está libre
    private BigDecimal total;   // null si está libre

    public boolean isOcupada() {
        return pedidoId != null;
    }
}
