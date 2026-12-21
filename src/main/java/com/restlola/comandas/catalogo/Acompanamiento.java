package com.restlola.comandas.catalogo;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "acompanamiento")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
public class Acompanamiento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TipoAcompanamiento tipo;

    @Column(nullable = false, length = 50)
    private String nombre;

    @Column(nullable = false)
    private Boolean disponible;

    @Column(nullable = false)
    private Boolean activo;
}