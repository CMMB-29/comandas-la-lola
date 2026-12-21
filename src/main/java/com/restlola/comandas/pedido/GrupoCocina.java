package com.restlola.comandas.pedido;

import lombok.Getter;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Varias líneas iguales de un mismo ticket, juntas en una sola fila de la cocina:
 * "3 × Tallarines verdes con milanesa" en vez de tres filas.
 * Los botones de la fila actúan sobre todas las líneas del grupo.
 */
@Getter
public class GrupoCocina {

    /** Una de las líneas del grupo: de ella se toma el nombre, la presa, la nota, etc. */
    private final PedidoDetalle muestra;
    /** true = fila de ENTRADAS: junta la entrada de los menús y las entradas sueltas iguales (se marcan "Lista"). */
    private final boolean entradaDeMenu;
    private int cantidad;
    private final List<Integer> ids = new ArrayList<>();

    GrupoCocina(PedidoDetalle muestra, boolean entradaDeMenu) {
        this.muestra = muestra;
        this.entradaDeMenu = entradaDeMenu;
    }

    void sumar(PedidoDetalle d) {
        cantidad += d.getCantidad();
        ids.add(d.getId());
    }

    /** Nombre de la entrada (de un menú o suelta). */
    public String getNombreEntrada() {
        return muestra.getEntrada() != null ? muestra.getEntrada().getNombreConUnidades() : muestra.getProducto().getNombreConUnidades();
    }

    /** La entrada ya salió de la cocina. */
    public boolean isEntradaHecha() {
        return hecha(muestra);
    }

    /** La entrada de esta fila va para llevar. */
    public boolean isEntradaLlevar() {
        return llevaEntrada(muestra);
    }

    static boolean llevaEntrada(PedidoDetalle d) {
        return d.getEntrada() != null ? Boolean.TRUE.equals(d.getEntradaLlevar()) : Boolean.TRUE.equals(d.getParaLlevar());
    }

    static boolean hecha(PedidoDetalle d) {
        return d.getEntrada() != null ? d.getEntradaLista() : d.getEstado() == EstadoDetalle.LISTO;
    }

    /** "12,15,18": va en un campo oculto del formulario. */
    public String getIdsTexto() {
        return ids.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    /** Clave para saber si dos líneas son "el mismo plato" para la cocina. */
    static String clave(PedidoDetalle d, boolean entradaDeMenu) {
        if (entradaDeMenu) {
            // La sopa de un menú y una sopa suelta van en la misma fila (si la suelta no trae nota)
            Integer entradaId = d.getEntrada() != null ? d.getEntrada().getId() : d.getProducto().getId();
            String nota = d.getEntrada() != null ? "" : texto(d.getNota());
            return "E|" + entradaId + "|" + hecha(d) + "|" + llevaEntrada(d) + "|" + d.getEditado() + "|" + nota;
        }
        return "L|" + d.getProducto().getId()
                + "|" + id(d.getPresa() == null ? null : d.getPresa().getId())
                + "|" + id(d.getPresa2() == null ? null : d.getPresa2().getId())
                + "|" + id(d.getCarne() == null ? null : d.getCarne().getId())
                + "|" + id(d.getCarne2() == null ? null : d.getCarne2().getId())
                + "|" + id(d.getMenestra() == null ? null : d.getMenestra().getId())
                + "|" + id(d.getGuarnicion() == null ? null : d.getGuarnicion().getId())
                + "|" + texto(d.getNota())
                + "|" + d.getParaLlevar() + "|" + texto(d.getExtras())
                + "|" + d.getEstado() + "|" + d.getEditado();
    }

    private static String id(Integer id) {
        return id == null ? "-" : id.toString();
    }

    private static String texto(String t) {
        return t == null ? "" : t.trim().toLowerCase();
    }
}
