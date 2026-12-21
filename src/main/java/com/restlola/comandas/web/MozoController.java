package com.restlola.comandas.web;

import com.restlola.comandas.pago.CajaService;
import com.restlola.comandas.pago.MetodoPago;
import com.restlola.comandas.pedido.EstadoPedido;
import com.restlola.comandas.pedido.Pedido;
import com.restlola.comandas.pedido.PedidoService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/mozo")
@RequiredArgsConstructor
public class MozoController {

    private final PedidoService pedidoService;
    private final CajaService cajaService;
    private final com.restlola.comandas.pedido.PedidoWebService pedidoWebService;

    // ================= Mapa de mesas =================

    @GetMapping({"", "/", "/mesas"})
    public String mesas(Model model) {
        cargarMesas(model);
        return "mozo/mesas";
    }

    /** Solo el bloque de mesas, para refrescar en tiempo real. */
    @GetMapping("/mesas/lista")
    public String mesasLista(Model model) {
        cargarMesas(model);
        return "mozo/mesas :: lista";
    }

    @PostMapping("/mesa/{id}/abrir")
    public String abrirMesa(@PathVariable Integer id, Authentication auth, RedirectAttributes flash) {
        try {
            Pedido p = pedidoService.abrirMesa(id, auth.getName());
            return "redirect:/mozo/pedido/" + p.getId();
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/mozo/mesas";
        }
    }

    @PostMapping("/llevar")
    public String paraLlevar(@RequestParam(required = false) String cliente, Authentication auth,
                             RedirectAttributes flash) {
        try {
            Pedido p = pedidoService.abrirParaLlevar(cliente, auth.getName());
            return "redirect:/mozo/pedido/" + p.getId();
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/mozo/mesas";
        }
    }

    // ================= Pedido =================

    @GetMapping("/pedido/{id}")
    public String pedido(@PathVariable Integer id, Model model, RedirectAttributes flash) {
        try {
            Pedido p = pedidoService.pedido(id);
            cargarLineas(p, model);
            if (p.getEstado() == EstadoPedido.ABIERTO) {
                model.addAttribute("opciones", pedidoService.opciones(p.getTipo()));
                if (p.getMesa() != null) {
                    model.addAttribute("mesasLibres", pedidoService.mesasLibres());
                    model.addAttribute("otrasMesas", pedidoService.otrasMesasAbiertas(p.getId()));
                }
            }
            return "mozo/pedido";
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/mozo/mesas";
        }
    }

    /** Solo las líneas del pedido, para refrescar en tiempo real. */
    @GetMapping("/pedido/{id}/lineas")
    public String pedidoLineas(@PathVariable Integer id, Model model) {
        cargarLineas(pedidoService.pedido(id), model);
        return "mozo/pedido :: lineas";
    }

    /** Uno o varios menús. entradaId y segundoId se repiten tantas veces como el mozo contó. */
    @PostMapping("/pedido/{id}/menu")
    public String agregarMenu(@PathVariable Integer id,
                              @RequestParam(required = false) List<Integer> entradaId,
                              @RequestParam(required = false) List<Integer> segundoId,
                              // Una por cada segundo, en el mismo orden ("" o 0 = no aplica)
                              @RequestParam(required = false) List<String> presaIds,
                              @RequestParam(required = false) List<String> presa2Ids,
                              @RequestParam(required = false) List<String> carneIds,
                              @RequestParam(required = false) List<String> carne2Ids,
                              // Acompañamiento de cada segundo (milanesa con papas fritas, la otra con frejoles)
                              @RequestParam(required = false) List<String> menestraIds,
                              @RequestParam(required = false) List<String> guarnicionIds,
                              // Platos a la carta (con contador) y lo elegido en cada uno
                              @RequestParam(required = false) List<Integer> cartaId,
                              @RequestParam(required = false) List<String> cartaPresaIds,
                              @RequestParam(required = false) List<String> cartaPresa2Ids,
                              @RequestParam(required = false) List<String> cartaCarneIds,
                              @RequestParam(required = false) List<String> cartaCarne2Ids,
                              // Por si llega una página vieja: una sola presa/carne para todos
                              @RequestParam(required = false) Integer presaId,
                              @RequestParam(required = false) Integer carneId,
                              @RequestParam(required = false) Integer menestraId,
                              @RequestParam(required = false) Integer guarnicionId,
                              @RequestParam(required = false) String nota,
                              @RequestParam(defaultValue = "false") boolean paraLlevar,
                              @RequestParam(defaultValue = "AQUI") String llevarParte,
                              @RequestParam(required = false) List<String> extras,
                              jakarta.servlet.http.HttpServletRequest request,
                              RedirectAttributes flash) {
        try {
            // AQUI = se come en la mesa; TODO / SEGUNDO / ENTRADA = algo va para llevar
            boolean llevar = paraLlevar || !"AQUI".equalsIgnoreCase(llevarParte);
            int n = segundoId == null ? 0 : segundoId.size();
            List<PedidoService.Eleccion> elecciones = new java.util.ArrayList<>();
            for (int i = 0; i < n; i++) {
                Integer presa = numero(presaIds, i);
                Integer carne = numero(carneIds, i);
                elecciones.add(new PedidoService.Eleccion(
                        presa != null || presaIds != null ? presa : presaId, numero(presa2Ids, i),
                        carne != null || carneIds != null ? carne : carneId, numero(carne2Ids, i),
                        numero(menestraIds, i), numero(guarnicionIds, i)));
            }
            int m = cartaId == null ? 0 : cartaId.size();
            List<PedidoService.Eleccion> eleccionesCarta = new java.util.ArrayList<>();
            for (int i = 0; i < m; i++) {
                eleccionesCarta.add(new PedidoService.Eleccion(numero(cartaPresaIds, i), numero(cartaPresa2Ids, i),
                        numero(cartaCarneIds, i), numero(cartaCarne2Ids, i)));
            }
            pedidoService.agregarMenus(id, entradaId, segundoId, elecciones, cartaId, eleccionesCarta,
                    menestraId, guarnicionId, nota, textos(request, "notas"), textos(request, "cartaNotas"),
                    llevar, llevarParte, extras);
            flash.addFlashAttribute("ok", "Enviado a cocina.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/mozo/pedido/" + id;
    }

    @PostMapping("/pedido/{id}/suelto")
    public String agregarSuelto(@PathVariable Integer id,
                                @RequestParam(required = false) Integer productoId,
                                @RequestParam(required = false) Integer presaId,
                                @RequestParam(required = false) String presa2Id,
                                @RequestParam(required = false) Integer carneId,
                                @RequestParam(required = false) String carne2Id,
                                @RequestParam(required = false) Integer menestraId,
                                @RequestParam(required = false) Integer guarnicionId,
                                @RequestParam(defaultValue = "1") Integer cantidad,
                                @RequestParam(required = false) String nota,
                                @RequestParam(defaultValue = "false") boolean paraLlevar,
                                @RequestParam(required = false) List<String> extras,
                                RedirectAttributes flash) {
        try {
            var eleccion = new PedidoService.Eleccion(presaId, numero(presa2Id), carneId, numero(carne2Id));
            pedidoService.agregarSuelto(id, productoId, eleccion, menestraId, guarnicionId, cantidad, nota,
                    paraLlevar, extras);
            flash.addFlashAttribute("ok", "Agregado al pedido.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/mozo/pedido/" + id;
    }

    /**
     * Varios productos con contador: bebidas y adicionales (arriba) o platos a la carta y sueltos (abajo).
     * Cada producto tocado trae su presa / carne / doble en el mismo orden ("" = no aplica).
     */
    @PostMapping("/pedido/{id}/sueltos")
    public String agregarSueltos(@PathVariable Integer id,
                                 @RequestParam(required = false) List<Integer> productoId,
                                 @RequestParam(required = false) List<String> presaIds,
                                 @RequestParam(required = false) List<String> presa2Ids,
                                 @RequestParam(required = false) List<String> carneIds,
                                 @RequestParam(required = false) List<String> carne2Ids,
                                 @RequestParam(required = false) Integer menestraId,
                                 @RequestParam(required = false) Integer guarnicionId,
                                 @RequestParam(required = false) String nota,
                                 @RequestParam(defaultValue = "false") boolean paraLlevar,
                                 @RequestParam(required = false) List<String> extras,
                                 jakarta.servlet.http.HttpServletRequest request,
                                 RedirectAttributes flash) {
        try {
            int n = productoId == null ? 0 : productoId.size();
            List<PedidoService.Eleccion> elecciones = new java.util.ArrayList<>();
            for (int i = 0; i < n; i++) {
                elecciones.add(new PedidoService.Eleccion(numero(presaIds, i), numero(presa2Ids, i),
                        numero(carneIds, i), numero(carne2Ids, i)));
            }
            pedidoService.agregarSueltos(id, productoId, elecciones, menestraId, guarnicionId, nota,
                    textos(request, "notas"), paraLlevar, extras);
            flash.addFlashAttribute("ok", "Agregado al pedido.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/mozo/pedido/" + id;
    }

    /**
     * Varios textos con el mismo nombre, tal cual llegan (las notas pueden tener comas:
     * "sin cebolla, poco arroz" no debe partirse en dos).
     */
    private static List<String> textos(jakarta.servlet.http.HttpServletRequest request, String nombre) {
        String[] v = request.getParameterValues(nombre);
        return v == null ? null : java.util.Arrays.asList(v);
    }

    /** "" o "0" = nada; "5" = 5. */
    private static Integer numero(String texto) {
        if (texto == null || texto.isBlank()) return null;
        try {
            int n = Integer.parseInt(texto.trim());
            return n > 0 ? n : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Integer numero(List<String> lista, int i) {
        return lista != null && i < lista.size() ? numero(lista.get(i)) : null;
    }

    /** Para llevar: poner o cambiar el nombre del cliente. */
    @PostMapping("/pedido/{id}/cliente")
    public String cambiarCliente(@PathVariable Integer id,
                                 @RequestParam(required = false) String cliente,
                                 RedirectAttributes flash) {
        try {
            pedidoService.cambiarCliente(id, cliente);
            flash.addFlashAttribute("ok", "Nombre guardado.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/mozo/pedido/" + id;
    }

    /** Volver a las mesas: si no se pidió nada, el pedido vacío se borra y la mesa queda libre. */
    @PostMapping("/pedido/{id}/salir")
    public String salir(@PathVariable Integer id) {
        pedidoService.descartarSiVacio(id);
        return "redirect:/mozo/mesas";
    }

    // ================= Mover y juntar mesas =================

    @PostMapping("/pedido/{id}/mover")
    public String moverMesa(@PathVariable Integer id,
                            @RequestParam(required = false) Integer mesaId,
                            RedirectAttributes flash) {
        try {
            Pedido p = pedidoService.moverMesa(id, mesaId);
            flash.addFlashAttribute("ok", "Pedido pasado a la mesa " + p.getMesa().getCodigo() + ".");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/mozo/pedido/" + id;
    }

    @PostMapping("/pedido/{id}/juntar")
    public String juntar(@PathVariable Integer id,
                         @RequestParam(required = false) Integer otroPedidoId,
                         RedirectAttributes flash) {
        try {
            pedidoService.juntar(id, otroPedidoId);
            flash.addFlashAttribute("ok", "Mesas juntadas: ahora es una sola cuenta.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/mozo/pedido/" + id;
    }

    @PostMapping("/detalle/{id}/anular")
    public String anularLinea(@PathVariable Integer id,
                              @RequestParam Integer pedidoId,
                              RedirectAttributes flash) {
        try {
            pedidoService.anularLinea(id);
            flash.addFlashAttribute("ok", "Línea quitada del pedido.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/mozo/pedido/" + pedidoId;
    }

    /** Quitar un plato: parte = entrada, segundo (del menú) o todo. Si hay varios iguales, quita uno. */
    @PostMapping("/detalle/{id}/quitar")
    public String quitarPlato(@PathVariable Integer id,
                              @RequestParam Integer pedidoId,
                              @RequestParam(defaultValue = "todo") String parte,
                              RedirectAttributes flash) {
        try {
            pedidoService.quitarPlato(id, parte);
            flash.addFlashAttribute("ok", switch (parte) {
                case "entrada" -> "Entrada quitada. El segundo queda solo.";
                case "segundo" -> "Segundo quitado. La entrada queda sola.";
                default -> "Plato quitado del pedido.";
            });
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/mozo/pedido/" + pedidoId;
    }

    @PostMapping("/detalle/{id}/editar")
    public String editarLinea(@PathVariable Integer id,
                              @RequestParam Integer pedidoId,
                              @RequestParam(required = false) Integer productoId,
                              @RequestParam(required = false) Integer cantidad,
                              @RequestParam(required = false) String nota,
                              @RequestParam(required = false) Integer entradaId,
                              @RequestParam(required = false) Boolean conEntrada,
                              @RequestParam(required = false) Integer presaId,
                              @RequestParam(required = false) String presa2Id,
                              @RequestParam(required = false) Integer carneId,
                              @RequestParam(required = false) String carne2Id,
                              @RequestParam(required = false) Integer menestraId,
                              @RequestParam(required = false) Integer guarnicionId,
                              @RequestParam(required = false) Boolean paraLlevar,
                              @RequestParam(required = false) Boolean entradaLlevar,
                              RedirectAttributes flash) {
        try {
            pedidoService.editarLinea(id, productoId, cantidad, nota, entradaId, conEntrada, presaId, numero(presa2Id),
                    carneId, numero(carne2Id), menestraId, guarnicionId, paraLlevar, entradaLlevar);
            flash.addFlashAttribute("ok", "Cambio guardado. La cocina ya lo ve.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/mozo/pedido/" + pedidoId;
    }

    @PostMapping("/detalle/{id}/entregar")
    public String entregarLinea(@PathVariable Integer id,
                                @RequestParam Integer pedidoId,
                                RedirectAttributes flash) {
        try {
            pedidoService.entregarLinea(id);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/mozo/pedido/" + pedidoId;
    }

    // ================= Auxiliares =================

    private void cargarMesas(Model model) {
        model.addAttribute("zonas", pedidoService.mapaMesas());
        var paraLlevar = pedidoService.paraLlevarAbiertos();
        model.addAttribute("paraLlevar", paraLlevar);
        model.addAttribute("diasLlevar", PedidoService.diasDe(paraLlevar));   // para filtrar por día
        model.addAttribute("resumenes", pedidoService.resumenAbiertos());
        model.addAttribute("pagados", cajaService.pagadoAbiertos());   // para cobrar deslizando: lo que falta
        model.addAttribute("pedidosWeb", pedidoWebService.pendientes());
    }

    private void cargarLineas(Pedido p, Model model) {
        model.addAttribute("pedido", p);
        // Para cobrar desde el mismo pedido: cuánto falta y lo que ya pagaron
        model.addAttribute("cuenta", cajaService.cuenta(p.getId()));
        model.addAttribute("pagos", cajaService.pagos(p.getId()));
        model.addAttribute("metodos", MetodoPago.values());
        model.addAttribute("etiqueta", PedidoService.etiqueta(p));
        model.addAttribute("lineas", pedidoService.lineas(p.getId()));
    }
}
