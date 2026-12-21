package com.restlola.comandas.catalogo;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.DynamicUpdate;

import java.math.BigDecimal;

@Entity
@Table(name = "producto")
@DynamicUpdate   // al guardar, solo actualiza las columnas que cambiaron (protege el stock)
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
public class Producto {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "categoria_id", nullable = false)
    private Categoria categoria;

    @Column(nullable = false, length = 80)
    private String nombre;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal precio;

    @Column(name = "recargo_menu", nullable = false, precision = 8, scale = 2)
    private BigDecimal recargoMenu;

    @Column(name = "lleva_presa", nullable = false)
    private Boolean llevaPresa;

    /** Se sirve con carne a elegir (ej. tallarines verdes con filete o milanesa). */
    @Column(name = "lleva_carne", nullable = false)
    private Boolean llevaCarne;

    /** Se sirve con menestra y guarnición a elegir (milanesa con papas fritas, filete con frejoles...). */
    @Column(name = "lleva_acompanamiento", nullable = false)
    private Boolean llevaAcompanamiento;

    @Column(nullable = false)
    private Boolean disponible;

    /** Porciones que quedan hoy. null = sin límite. Si el plato usa las porciones de otro, se ignora. */
    @Column
    private Integer stock;

    /**
     * Plato cuyas porciones usa este (Filete al vapor -> "Filete", Pescado al vapor -> "Pescado frito").
     * Así los dos descuentan del mismo contador. Null = usa las suyas.
     */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "stock_de_id")
    private Producto stockDe;

    /** Unidades que trae una porción (ej. tequeños = 4). null = no aplica. */
    @Column(name = "unidades_porcion")
    private Integer unidadesPorcion;

    @Column(nullable = false)
    private Boolean activo;

    /** Se ve en la carta pública (pedidos por el link). Las bebidas en botella son solo para el local. */
    @Column(name = "en_carta_publica", nullable = false)
    private Boolean enCartaPublica = true;

    @Column(nullable = false)
    private Integer orden;

    // ---------- Ayudas para las pantallas (no son columnas) ----------

    /**
     * Plato que ya ES la carne (milanesa, filete, chuleta, pescado frito...): no se elige carne,
     * pero se puede pedir una carne adicional (con extra). Son los que llevan menestra y guarnición.
     */
    public boolean isCarneAdicional() {
        return Boolean.TRUE.equals(llevaAcompanamiento) && !Boolean.TRUE.equals(llevaCarne)
                && !Boolean.TRUE.equals(llevaPresa);
    }

    /** El plato que guarda las porciones: el de {@link #stockDe} o este mismo. */
    public Producto getFuenteStock() {
        return stockDe != null ? stockDe : this;
    }

    /** Porciones que quedan (las del plato del que descuenta). null = sin límite. */
    public Integer getStock() {
        return stockDe != null ? stockDe.getStock() : stock;
    }

    public boolean isAgotado() {
        Integer s = getStock();
        return s != null && s <= 0;
    }

    /** "Tequeños (4 und.)" o solo el nombre. */
    public String getNombreConUnidades() {
        return unidadesPorcion != null ? nombre + " (" + unidadesPorcion + " und.)" : nombre;
    }

    /** " · quedan 5", " · agotado" o vacío si no hay límite. */
    public String getTextoStock() {
        Integer s = getStock();
        if (s == null) return "";
        return s <= 0 ? " · agotado" : " · quedan " + s;
    }
}
