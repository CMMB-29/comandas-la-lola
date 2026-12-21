package com.restlola.comandas.catalogo;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

/** Una categoría de la carta con sus productos, para mostrarla en pantalla. */
@Getter
@AllArgsConstructor
public class SeccionCarta {

    private String codigo;
    private String nombre;
    private List<Producto> productos;
}
