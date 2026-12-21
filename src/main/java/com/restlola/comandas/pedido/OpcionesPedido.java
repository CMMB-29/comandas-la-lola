package com.restlola.comandas.pedido;

import com.restlola.comandas.catalogo.Acompanamiento;
import com.restlola.comandas.catalogo.Carne;
import com.restlola.comandas.catalogo.Presa;
import com.restlola.comandas.catalogo.Producto;
import com.restlola.comandas.catalogo.SeccionCarta;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Lo que el mozo puede elegir hoy al tomar un pedido (solo lo disponible). */
@Getter
@AllArgsConstructor
public class OpcionesPedido {

    private List<Producto> entradas;
    private List<Producto> segundos;
    private List<SeccionCarta> sueltos;
    private List<Presa> presas;
    /** Por plato con presa: JSON con cuánto queda de cada presa, ej. {"1":6,"2":0,"3":null} */
    private Map<Integer, String> presasJson;
    private List<Carne> carnes;
    private List<Acompanamiento> menestras;
    private List<Acompanamiento> guarniciones;
    private BigDecimal precioMenu;
    /** Precio del menú cuando un plato de una mesa se pide para llevar. */
    private BigDecimal precioMenuLlevar;
    /** Precio del menú para comer en el local (para mostrar los dos precios). */
    private BigDecimal precioMenuSalon;
    /** Extra por la segunda presa o carne (presa doble). */
    private BigDecimal precioExtraDoble;
    /** Extras gratis que se pueden pedir para llevar (cubiertos, ají...). */
    private List<String> extrasLlevar;
}
