package com.restlola.comandas.pedido;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

/** Un bloque de mesas (M, A o B) para el mapa del mozo. */
@Getter
@AllArgsConstructor
public class ZonaMesas {

    private String zona;
    private List<MesaVista> mesas;
}
