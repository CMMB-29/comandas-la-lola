package com.restlola.comandas.catalogo;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "presa")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
public class Presa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, unique = true, length = 30)
    private String nombre;

    @Column(nullable = false)
    private Boolean activo;
}