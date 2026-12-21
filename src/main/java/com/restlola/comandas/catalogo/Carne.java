package com.restlola.comandas.catalogo;

import jakarta.persistence.*;
import lombok.*;

/** Carne a elegir en algunos segundos (filete, milanesa, chuleta, pollo...). */
@Entity
@Table(name = "carne")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
public class Carne {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, unique = true, length = 40)
    private String nombre;

    @Column(nullable = false)
    private Boolean disponible;

    @Column(nullable = false)
    private Boolean activo;

    /**
     * El plato cuyo stock usa esta carne (Chuleta -> "Chuleta", Hígado -> "Hígado frito").
     * Así un tallarín con chuleta descuenta una chuleta. Null = sin límite.
     */
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "producto_id")
    private Producto producto;

    public Carne(Integer id, String nombre, Boolean disponible, Boolean activo) {
        this(id, nombre, disponible, activo, null);
    }

    /** Cuántas quedan (las del plato unido); null = sin límite. */
    public Integer getStock() {
        return producto == null ? null : producto.getStock();
    }

    public boolean isAgotado() {
        Integer s = getStock();
        return s != null && s <= 0;
    }
}
