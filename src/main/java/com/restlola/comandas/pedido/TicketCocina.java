package com.restlola.comandas.pedido;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Un pedido tal como lo ve la cocina: a quién va y qué hay que preparar. */
@Getter
@AllArgsConstructor
public class TicketCocina {

    private Integer pedidoId;
    private String etiqueta;      // "Mesa A3" o "Llevar · Juan"
    private boolean paraLlevar;
    private long segundosEspera;  // tiempo de espera de la línea más antigua (ojo: getSegundos() son los platos)
    private List<PedidoDetalle> lineas;

    /** Desde aquí el pedido se pone AMARILLO en la cocina. */
    public static final int MINUTOS_ATENCION = 10;
    /** Desde aquí el pedido se pone ROJO (y suena un aviso). */
    public static final int MINUTOS_DEMORA = 20;

    public long getMinutos() {
        return segundosEspera / 60;
    }

    /** 20 minutos o más esperando: rojo. */
    public boolean isDemorado() {
        return getMinutos() >= MINUTOS_DEMORA;
    }

    /** Entre 10 y 20 minutos: amarillo. */
    public boolean isAtencion() {
        return !isDemorado() && getMinutos() >= MINUTOS_ATENCION;
    }

    /** Clase de color del ticket: a-tiempo (verde), atencion (amarillo) o demorado (rojo). */
    public String getNivel() {
        return isDemorado() ? "demorado" : isAtencion() ? "atencion" : "a-tiempo";
    }

    // ---------- Secciones del ticket, con los platos iguales juntos ----------

    /** ENTRADAS: las entradas de los menús y las entradas sueltas. */
    public List<GrupoCocina> getEntradas() {
        Map<String, GrupoCocina> grupos = new LinkedHashMap<>();
        for (PedidoDetalle d : lineas) {
            if (d.getEntrada() != null || esCategoria(d, "ENTRADA")) {
                agrupar(grupos, d, true);
            }
        }
        return new ArrayList<>(grupos.values());
    }

    /** SEGUNDOS: el segundo de cada menú, los segundos sueltos y los platos a la carta. */
    public List<GrupoCocina> getSegundos() {
        return agruparLineas(d -> d.getEntrada() != null || esCategoria(d, "SEGUNDO") || esCategoria(d, "CARTA"));
    }

    /** OTROS: adicionales, tápers... */
    public List<GrupoCocina> getOtros() {
        return agruparLineas(d -> d.getEntrada() == null
                && !esCategoria(d, "ENTRADA") && !esCategoria(d, "SEGUNDO") && !esCategoria(d, "CARTA"));
    }

    private List<GrupoCocina> agruparLineas(Predicate<PedidoDetalle> filtro) {
        Map<String, GrupoCocina> grupos = new LinkedHashMap<>();
        for (PedidoDetalle d : lineas) {
            if (filtro.test(d)) agrupar(grupos, d, false);
        }
        return new ArrayList<>(grupos.values());
    }

    private static void agrupar(Map<String, GrupoCocina> grupos, PedidoDetalle d, boolean entradaDeMenu) {
        grupos.computeIfAbsent(GrupoCocina.clave(d, entradaDeMenu), k -> new GrupoCocina(d, entradaDeMenu)).sumar(d);
    }

    private static boolean esCategoria(PedidoDetalle d, String codigo) {
        return codigo.equals(d.getProducto().getCategoria().getCodigo());
    }
}
