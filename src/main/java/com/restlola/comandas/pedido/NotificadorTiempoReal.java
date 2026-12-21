package com.restlola.comandas.pedido;

import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Avisa por WebSocket a todas las pantallas abiertas que algo cambió.
 * Se envía DESPUÉS de guardar en la BD, para que las pantallas lean datos ya guardados.
 */
@Component
@RequiredArgsConstructor
public class NotificadorTiempoReal {

    private final SimpMessagingTemplate messaging;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void alCambiarPedido(CambioPedidoEvent evento) {
        messaging.convertAndSend("/topic/pedidos", String.valueOf(evento.pedidoId()));
        messaging.convertAndSend("/topic/cocina", evento.nuevoParaCocina() ? "nuevo" : "cambio");
    }
}
