package com.restlola.comandas.catalogo;

import jakarta.persistence.*;
import lombok.*;

/** Cuántas presas de un tipo quedan para un plato (ej. Pollo al horno · Pierna · 6). */
@Entity
@Table(name = "producto_presa")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
public class ProductoPresa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "producto_id", nullable = false)
    private Producto producto;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "presa_id", nullable = false)
    private Presa presa;

    /** null = sin límite, 0 = no quedan. */
    @Column
    private Integer stock;
}
