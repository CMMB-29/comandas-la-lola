package com.restlola.comandas.web;

import com.restlola.comandas.catalogo.CatalogoService;
import com.restlola.comandas.catalogo.Producto;
import com.restlola.comandas.catalogo.SeccionCarta;
import com.restlola.comandas.pedido.OpcionesPedido;
import com.restlola.comandas.pedido.PedidoService;
import com.restlola.comandas.pedido.PedidoWeb;
import com.restlola.comandas.pedido.PedidoWebService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import com.restlola.comandas.pedido.TipoPedido;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Carta pública (sin usuario): el cliente ve lo que hay hoy, arma su pedido para llevar
 * y lo envía al WhatsApp del restaurante. No guarda nada en el sistema: el mozo lo confirma
 * y lo registra como "Para llevar".
 */
@Controller
@RequiredArgsConstructor
public class CartaPublicaController {

    private static final DateTimeFormatter FECHA =
            DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", Locale.forLanguageTag("es-PE"));

    private final CatalogoService catalogoService;
    private final PedidoService pedidoService;
    private final PedidoWebService pedidoWebService;

    @GetMapping("/carta")
    public String carta(Model model) {
        boolean activa = catalogoService.cartaPublicaActiva();
        model.addAttribute("activa", activa);
        String hoy = LocalDate.now(java.time.ZoneId.of("America/Lima")).format(FECHA);
        model.addAttribute("hoy", hoy.substring(0, 1).toUpperCase() + hoy.substring(1));
        if (!activa) {
            return "publico/carta";
        }
        OpcionesPedido o = pedidoService.opciones(TipoPedido.LLEVAR);
        List<Producto> carta = new ArrayList<>();
        List<Producto> bebidas = new ArrayList<>();
        List<Producto> adicionales = new ArrayList<>();
        // Solo lo marcado "En la carta web" (las bebidas en botella son solo para el local)
        for (SeccionCarta s : o.getSueltos()) {
            if ("CARTA".equals(s.getCodigo())) {
                s.getProductos().stream().filter(p -> Boolean.TRUE.equals(p.getEnCartaPublica())).forEach(carta::add);
            }
            if ("BEBIDA".equals(s.getCodigo()) || "ADICIONAL".equals(s.getCodigo())) {
                s.getProductos().stream()
                        .filter(p -> Boolean.TRUE.equals(p.getEnCartaPublica()))
                        .filter(p -> !p.getLlevaPresa() && !p.getLlevaCarne())
                        .forEach("BEBIDA".equals(s.getCodigo()) ? bebidas::add : adicionales::add);
            }
        }
        model.addAttribute("o", o);
        model.addAttribute("platosCarta", carta);
        model.addAttribute("bebidas", bebidas);
        model.addAttribute("adicionales", adicionales);
        model.addAttribute("whatsapp", catalogoService.whatsappPedidos());
        model.addAttribute("menuLlevar", o.getPrecioMenuLlevar());
        model.addAttribute("precioDelivery", catalogoService.precioMenu(CatalogoService.PRECIO_DELIVERY));
        return "publico/carta";
    }

    // =====================================================
    //  Pedido directo al sistema (queda por confirmar)
    // =====================================================

    /**
     * Llega el pedido del cliente. Cada plato viene en listas alineadas (tipo, cantidad, entradaId, productoId,
     * presaId...), "" = no aplica. Responde JSON: { ok, codigo, total } o { ok:false, error }.
     */
    @PostMapping("/carta/pedido")
    public ResponseEntity<String> pedir(HttpServletRequest req) {
        try {
            String[] tipos = req.getParameterValues("tipo");
            int n = tipos == null ? 0 : tipos.length;
            List<PedidoWebService.Item> items = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                items.add(new PedidoWebService.Item(tipos[i], entero(req, "cantidad", i, 1),
                        id(req, "entradaId", i), id(req, "productoId", i), id(req, "presaId", i), id(req, "presa2Id", i),
                        id(req, "carneId", i), id(req, "carne2Id", i), id(req, "menestraId", i), id(req, "guarnicionId", i)));
            }
            // Campo trampa: las personas no lo ven; los robots lo llenan
            String trampa = req.getParameter("web");
            if (trampa != null && !trampa.isBlank()) {
                return json(200, "{\"ok\":true,\"codigo\":\"------\",\"total\":\"0.00\"}");
            }
            PedidoWeb w = pedidoWebService.crear(req.getParameter("nombre"), req.getParameter("telefono"),
                    req.getParameter("entrega"), req.getParameter("direccion"), req.getParameter("distrito"), req.getParameter("hora"),
                    req.getParameter("nota"), items, ip(req));
            return json(200, "{\"ok\":true,\"codigo\":\"" + w.getCodigo() + "\",\"total\":\""
                    + w.getTotal().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() + "\"}");
        } catch (IllegalArgumentException e) {
            return json(400, "{\"ok\":false,\"error\":" + texto(e.getMessage()) + "}");
        } catch (RuntimeException e) {
            return json(400, "{\"ok\":false,\"error\":" + texto("No se pudo enviar el pedido. Intenta otra vez.") + "}");
        }
    }

    /** Cómo va el pedido: PENDIENTE, ACEPTADO o RECHAZADO (con el motivo). */
    @GetMapping("/carta/pedido/{codigo}")
    public ResponseEntity<String> estado(@PathVariable String codigo) {
        PedidoWeb w = pedidoWebService.porCodigo(codigo);
        if (w == null) return json(404, "{\"ok\":false}");
        return json(200, "{\"ok\":true,\"estado\":\"" + w.getEstado() + "\",\"motivo\":" + texto(w.getMotivo())
                + ",\"total\":\"" + w.getTotal().setScale(2, java.math.RoundingMode.HALF_UP).toPlainString() + "\"}");
    }

    private static ResponseEntity<String> json(int estado, String cuerpo) {
        return ResponseEntity.status(estado).contentType(MediaType.APPLICATION_JSON)
                .header("Cache-Control", "no-store").body(cuerpo);
    }

    /** Texto como valor JSON (con comillas y escapes), o null. */
    private static String texto(String s) {
        if (s == null) return "null";
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> { if (c < 0x20) b.append(String.format("\\u%04x", (int) c)); else b.append(c); }
            }
        }
        return b.append('"').toString();
    }

    private static Integer id(HttpServletRequest req, String nombre, int i) {
        String[] v = req.getParameterValues(nombre);
        if (v == null || i >= v.length || v[i] == null || v[i].isBlank()) return null;
        try { return Integer.valueOf(v[i].trim()); } catch (NumberFormatException e) { return null; }
    }

    private static int entero(HttpServletRequest req, String nombre, int i, int porDefecto) {
        Integer x = id(req, nombre, i);
        return x == null ? porDefecto : x;
    }

    /** IP del cliente (Render pasa la real en X-Forwarded-For). */
    private static String ip(HttpServletRequest req) {
        String f = req.getHeader("X-Forwarded-For");
        if (f != null && !f.isBlank()) return f.split(",")[0].trim();
        return req.getRemoteAddr();
    }
}
