package com.restlola.comandas.mesa;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "mesa")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
public class Mesa {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, unique = true, length = 5)
    private String codigo;

    @Column(nullable = false, length = 5)
    private String zona;

    @Column(nullable = false)
    private Integer numero;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private EstadoMesa estado;

    @Column(nullable = false)
    private Boolean activo;
}