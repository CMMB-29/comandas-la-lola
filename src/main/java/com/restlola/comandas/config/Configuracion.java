package com.restlola.comandas.config;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "configuracion")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
public class Configuracion {

    @Id
    @Column(length = 50)
    private String clave;

    @Column(nullable = false, length = 100)
    private String valor;

    @Column(length = 150)
    private String descripcion;
}