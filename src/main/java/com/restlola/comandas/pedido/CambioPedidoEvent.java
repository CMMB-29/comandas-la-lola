package com.restlola.comandas.pedido;

/**
 * Se publica cada vez que un pedido cambia.
 * nuevoParaCocina = true cuando entra algo nuevo que la cocina debe preparar (suena la alerta).
 */
public record CambioPedidoEvent(Integer pedidoId, boolean nuevoParaCocina) {
}
