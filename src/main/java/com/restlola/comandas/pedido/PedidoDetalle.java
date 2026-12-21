package com.restlola.comandas.pedido;

import com.restlola.comandas.catalogo.Acompanamiento;
import com.restlola.comandas.catalogo.Carne;
import com.restlola.comandas.catalogo.Presa;
import com.restlola.comandas.catalogo.Producto;
import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "pedido_detalle")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
public class PedidoDetalle {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pedido_id", nullable = false)
    private Pedido pedido;

    @Enumerated(EnumType.STRING)
    @Column(name = "tipo_linea", nullable = false, length = 10)
    private TipoLinea tipoLinea;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "entrada_id")
    private Producto entrada;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "presa_id")
    private Presa presa;

    /** Presa doble: la segunda presa (pierna + pecho). Se cobra un extra. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "presa2_id")
    private Presa presa2;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "carne_id")
    private Carne carne;

    /** Carne doble: la segunda carne (filete + milanesa). Se cobra un extra. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "carne2_id")
    private Carne carne2;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "menestra_id")
    private Acompanamiento menestra;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "guarnicion_id")
    private Acompanamiento guarnicion;

    @Column(nullable = false)
    private Integer cantidad;

    @Column(name = "precio_unitario", nullable = false, precision = 8, scale = 2)
    private BigDecimal precioUnitario;

    @Column(length = 150)
    private String nota;

    /** El plato va en táper (en una mesa o en un pedido para llevar). */
    @Column(name = "para_llevar", nullable = false)
    private Boolean paraLlevar = false;

    /** En un menú: la entrada va para llevar (paraLlevar es del segundo). Ej: sopa para comer y segundo para llevar. */
    @Column(name = "entrada_llevar", nullable = false)
    private Boolean entradaLlevar = false;

    /** Lo que va en la bolsa, gratis. Ej: "Cubiertos, Ají, Limón". */
    @Column(length = 120)
    private String extras;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private EstadoDetalle estado;

    /** El mozo la cambió después de enviarla a la cocina. */
    @Column(nullable = false)
    private Boolean editado = false;

    /** En un menú: la cocina ya tiene lista la entrada (sale antes que el segundo). */
    @Column(name = "entrada_lista", nullable = false)
    private Boolean entradaLista = false;

    @Column(name = "creado_en", insertable = false, updatable = false)
    private LocalDateTime creadoEn;

    /**
     * Lo que acompaña al plato, escrito como se dice en el restaurante:
     * "con filete y papas fritas", "con frejoles y arroz".
     * Si el nombre del plato ya dice "con" (Arroz con pollo), sigue con "y": "y papas fritas".
     * Devuelve null si el plato va solo. Las relaciones deben venir cargadas (las consultas usan join fetch).
     */
    public String getAcompanamiento() {
        java.util.List<String> partes = new java.util.ArrayList<>();
        if (carne != null) partes.add(minuscula(carne.getNombre()));
        if (menestra != null) partes.add(minuscula(menestra.getNombre()));
        if (guarnicion != null) partes.add(minuscula(guarnicion.getNombre()));
        if (partes.isEmpty()) {
            return null;
        }
        boolean yaDiceCon = producto != null && producto.getNombre() != null
                && (" " + producto.getNombre().toLowerCase() + " ").contains(" con ");
        String inicio = yaDiceCon ? "y " : "con ";
        if (partes.size() == 1) {
            return inicio + partes.get(0);
        }
        String ultimo = partes.remove(partes.size() - 1);
        return inicio + String.join(", ", partes) + (yaDiceCon ? ", " : " y ") + ultimo;
    }

    /** La presa entre paréntesis, junto al nombre: "(pierna)". */
    public String getPresaTexto() {
        if (presa == null) return null;
        return "(" + minuscula(presa.getNombre()) + ")";
    }

    /**
     * Lo adicional (con extra) va SIEMPRE al final, después del plato completo:
     * "Milanesa con papas fritas + milanesa adicional", "Seco de pollo (pierna) con frejoles + pecho adicional".
     */
    public String getAdicionalTexto() {
        StringBuilder t = new StringBuilder();
        if (presa2 != null) t.append("+ ").append(minuscula(presa2.getNombre())).append(" adicional");
        if (carne2 != null) t.append(t.length() > 0 ? " " : "").append("+ ").append(minuscula(carne2.getNombre())).append(" adicional");
        return t.length() > 0 ? t.toString() : null;
    }

    /** Cuántos extras de "doble" lleva cada plato de esta línea (0, 1 o 2). */
    public int getDobles() {
        return (presa2 != null ? 1 : 0) + (carne2 != null ? 1 : 0);
    }

    public boolean isDoble() {
        return getDobles() > 0;
    }

    /** "Papas fritas" -> "papas fritas" (respeta siglas como "BBQ"). */
    private static String minuscula(String texto) {
        if (texto == null || texto.isEmpty()) return "";
        boolean sigla = texto.length() > 1 && Character.isUpperCase(texto.charAt(1));
        return sigla ? texto : Character.toLowerCase(texto.charAt(0)) + texto.substring(1);
    }

    /** Algo de esta línea va en táper (la entrada, el plato o los dos). */
    public boolean isAlgoParaLlevar() {
        return Boolean.TRUE.equals(paraLlevar) || (entrada != null && Boolean.TRUE.equals(entradaLlevar));
    }
}
