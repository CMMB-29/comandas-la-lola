package com.restlola.comandas.web;

import com.restlola.comandas.catalogo.CatalogoService;
import com.restlola.comandas.catalogo.TipoAcompanamiento;
import com.restlola.comandas.reporte.ExcelVentas;
import com.restlola.comandas.reporte.ReporteRango;
import com.restlola.comandas.reporte.ReporteService;
import com.restlola.comandas.usuario.Rol;
import com.restlola.comandas.usuario.Usuario;
import com.restlola.comandas.usuario.UsuarioForm;
import com.restlola.comandas.usuario.UsuarioService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.net.URI;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final CatalogoService catalogoService;
    private final UsuarioService usuarioService;
    private final ReporteService reporteService;
    private final ExcelVentas excelVentas;

    // ================= Inicio =================

    @GetMapping({"", "/"})
    public String raiz() {
        return "redirect:/admin/dashboard";
    }

    @GetMapping("/dashboard")
    public String dashboard(Model model) {
        model.addAttribute("usuariosActivos", usuarioService.contarActivos());
        model.addAttribute("productosDisponibles", catalogoService.productosDisponibles());
        model.addAttribute("precioSalon", catalogoService.precioMenu(CatalogoService.PRECIO_MENU_SALON));
        model.addAttribute("precioLlevar", catalogoService.precioMenu(CatalogoService.PRECIO_MENU_LLEVAR));
        model.addAttribute("ventasHoy", reporteService.obtenerResumenDelDia(LocalDate.now()));
        return "admin/dashboard";
    }

    // ================= Ventas =================

    @GetMapping("/ventas")
    public String ventas(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
                         Model model) {
        LocalDate[] rango = rango(desde, hasta, fecha);
        try {
            model.addAttribute("r", reporteService.reporte(rango[0], rango[1]));
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            LocalDate hoy = LocalDate.now();
            model.addAttribute("r", reporteService.reporte(hoy, hoy));
        }
        model.addAttribute("rangos", reporteService.rangosRapidos());
        return "admin/ventas";
    }

    /** Descarga el reporte del rango en Excel. */
    @GetMapping("/ventas/excel")
    public ResponseEntity<byte[]> ventasExcel(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        LocalDate[] rango = rango(desde, hasta, null);
        ReporteRango r;
        try {
            r = reporteService.reporte(rango[0], rango[1]);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create("/admin/ventas")).build();
        }
        byte[] archivo = excelVentas.generar(r);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(ExcelVentas.nombreArchivo(r)).build().toString())
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(archivo);
    }

    /** Si no eligen nada: hoy. Si eligen un solo día (?fecha=...), ese día. */
    private static LocalDate[] rango(LocalDate desde, LocalDate hasta, LocalDate fecha) {
        LocalDate hoy = LocalDate.now();
        if (fecha != null) return new LocalDate[]{fecha, fecha};
        LocalDate d = desde != null ? desde : (hasta != null ? hasta : hoy);
        LocalDate h = hasta != null ? hasta : (desde != null ? desde : hoy);
        return new LocalDate[]{d, h};
    }

    // ================= Imagen del menú (para WhatsApp) =================

    /**
     * Arma los textos de la imagen del día con lo que está marcado "Hay hoy" en la carta.
     * En la pantalla se pueden corregir antes de crear el PNG. Formato: una línea por plato,
     * y si lleva precio: "Ceviche = 20".
     */
    @GetMapping("/menu-imagen")
    public String menuImagen(Model model) {
        BigDecimal salon = catalogoService.precioMenu(CatalogoService.PRECIO_MENU_SALON);
        String carnes = catalogoService.carnesDisponibles().stream()
                .map(c -> c.getNombre())
                .collect(java.util.stream.Collectors.joining("/"));
        java.util.List<String> entradas = new java.util.ArrayList<>();
        java.util.List<String> segundos = new java.util.ArrayList<>();
        java.util.List<String> carta = new java.util.ArrayList<>();
        java.util.List<com.restlola.comandas.catalogo.Producto> bebidasHoy = new java.util.ArrayList<>();
        for (var seccion : catalogoService.seccionesCarta()) {
            for (var p : seccion.getProductos()) {
                if (!p.getDisponible() || p.isAgotado()) continue;
                switch (seccion.getCodigo()) {
                    case "ENTRADA" -> entradas.add(p.getNombre()
                            + (p.getRecargoMenu().signum() > 0 ? " = " + soles(salon.add(p.getRecargoMenu())) : ""));
                    case "SEGUNDO" -> segundos.add(p.getNombre()
                            + (p.getLlevaCarne() && !carnes.isEmpty() ? " con " + carnes : "")
                            + (p.getRecargoMenu().signum() > 0 ? " = " + soles(salon.add(p.getRecargoMenu())) : ""));
                    case "CARTA" -> carta.add(p.getNombre() + " = " + soles(p.getPrecio()));
                    case "ADICIONAL", "BEBIDA" -> bebidasHoy.add(p);
                    default -> { }
                }
            }
        }
        model.addAttribute("precioMenu", soles(salon));
        model.addAttribute("textoEntradas", String.join("\n", entradas));
        model.addAttribute("textoSegundos", String.join("\n", segundos));
        model.addAttribute("textoCarta", String.join("\n", carta));
        model.addAttribute("textoBebidas", String.join("\n", bebidasCortas(bebidasHoy)));
        return "admin/menu-imagen";
    }

    /**
     * Para la imagen no van todas las bebidas: solo las de siempre, con el precio de la carta.
     * Se busca por nombre (ej. "Inca Kola 600 ml" -> "Inca Kola"); si no hay hoy, no sale.
     */
    private static java.util.List<String> bebidasCortas(java.util.List<com.restlola.comandas.catalogo.Producto> hoy) {
        record Busca(String etiqueta, String palabra, String prefiere) { }
        java.util.List<Busca> buscar = java.util.List.of(
                new Busca("Huevo adicional", "huevo", ""),
                new Busca("Chicha morada", "chicha", "1 l"),
                new Busca("Inca Kola", "inca", "600"),
                new Busca("Coca-Cola", "coca", "600"),
                new Busca("Agua mineral", "agua", ""));
        java.util.List<String> lineas = new java.util.ArrayList<>();
        for (Busca b : buscar) {
            java.util.List<com.restlola.comandas.catalogo.Producto> candidatos = hoy.stream()
                    .filter(p -> {
                        String n = p.getNombre().toLowerCase();
                        return n.contains(b.palabra()) && !n.contains("zero");
                    }).toList();
            if (candidatos.isEmpty()) continue;
            var elegido = candidatos.stream()
                    .filter(p -> !b.prefiere().isEmpty() && p.getNombre().toLowerCase().contains(b.prefiere())
                            && !p.getNombre().contains("1/2"))
                    .findFirst().orElse(candidatos.get(0));
            lineas.add(b.etiqueta() + " = " + soles(elegido.getPrecio()));
        }
        return lineas;
    }

    /** 20.00 -> "20", 19.50 -> "19.50" */
    private static String soles(BigDecimal monto) {
        if (monto == null) return "0";
        BigDecimal m = monto.setScale(2, java.math.RoundingMode.HALF_UP);
        return m.stripTrailingZeros().scale() <= 0 ? m.setScale(0, java.math.RoundingMode.HALF_UP).toPlainString() : m.toPlainString();
    }

    // ================= Carta del día =================

    @GetMapping("/carta")
    public String carta(Model model) {
        model.addAttribute("secciones", catalogoService.seccionesCarta());
        model.addAttribute("menestras", catalogoService.acompanamientos(TipoAcompanamiento.MENESTRA));
        model.addAttribute("guarniciones", catalogoService.acompanamientos(TipoAcompanamiento.GUARNICION));
        model.addAttribute("carnes", catalogoService.carnes());
        model.addAttribute("segundosCarne", catalogoService.segundosActivos());
        model.addAttribute("presasPorProducto", catalogoService.presasPorProducto());
        model.addAttribute("precioSalon", catalogoService.precioMenu(CatalogoService.PRECIO_MENU_SALON));
        model.addAttribute("precioLlevar", catalogoService.precioMenu(CatalogoService.PRECIO_MENU_LLEVAR));
        model.addAttribute("precioExtraDoble", catalogoService.precioMenu(CatalogoService.PRECIO_PRESA_EXTRA));
        model.addAttribute("whatsappPedidos", catalogoService.whatsappPedidos());
        model.addAttribute("cartaPublica", catalogoService.cartaPublicaActiva());
        model.addAttribute("precioDelivery", catalogoService.precioMenu(CatalogoService.PRECIO_DELIVERY));
        return "admin/carta";
    }

    @PostMapping("/carta/whatsapp")
    public String cambiarWhatsapp(@RequestParam(required = false) String numero,
                                  @RequestParam(required = false) BigDecimal delivery,
                                  RedirectAttributes flash) {
        try {
            if (delivery != null) catalogoService.cambiarPrecioDelivery(delivery);
            String guardado = catalogoService.cambiarWhatsappPedidos(numero);
            flash.addFlashAttribute("ok", guardado.isEmpty()
                    ? "Se quitó el número. La carta pública quedó apagada."
                    : "WhatsApp y delivery guardados.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/carta#carta-publica";
    }

    @PostMapping("/carta/publica")
    public String cambiarCartaPublica(RedirectAttributes flash) {
        try {
            boolean activa = catalogoService.cambiarCartaPublica();
            flash.addFlashAttribute("ok", activa
                    ? "Carta pública activada: ya puedes compartir el link."
                    : "Carta pública apagada: el link muestra que no hay pedidos por ahora.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/carta#carta-publica";
    }

    @PostMapping("/carta/producto/{id}/disponible")
    public String cambiarDisponible(@PathVariable Integer id, RedirectAttributes flash) {
        try {
            String categoria = catalogoService.cambiarDisponible(id);
            return "redirect:/admin/carta#cat-" + categoria;
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/carta";
        }
    }

    @PostMapping("/carta/producto/{id}/recargo")
    public String cambiarRecargo(@PathVariable Integer id,
                                 @RequestParam(required = false) BigDecimal recargo,
                                 RedirectAttributes flash) {
        try {
            String categoria = catalogoService.cambiarRecargo(id, recargo);
            flash.addFlashAttribute("ok", "Precio en el menú actualizado.");
            return "redirect:/admin/carta#cat-" + categoria;
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/carta";
        }
    }

    @PostMapping("/carta/producto")
    public String agregarProducto(@RequestParam(required = false) String categoria,
                                  @RequestParam(required = false) String nombre,
                                  @RequestParam(required = false) BigDecimal precio,
                                  @RequestParam(defaultValue = "false") boolean llevaPresa,
                                  RedirectAttributes flash) {
        try {
            String codigo = catalogoService.agregarProducto(categoria, nombre, precio, llevaPresa);
            flash.addFlashAttribute("ok", "Agregado a la carta. Ya aparece para el mozo.");
            return "redirect:/admin/carta#cat-" + codigo;
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/carta#nuevo-plato";
        }
    }

    @PostMapping("/carta/producto/{id}/precio")
    public String cambiarPrecio(@PathVariable Integer id,
                                @RequestParam BigDecimal precio,
                                RedirectAttributes flash) {
        try {
            String categoria = catalogoService.cambiarPrecio(id, precio);
            flash.addFlashAttribute("ok", "Precio actualizado.");
            return "redirect:/admin/carta#cat-" + categoria;
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/carta";
        }
    }

    @PostMapping("/carta/acompanamiento/{id}/disponible")
    public String cambiarDisponibleAcompanamiento(@PathVariable Integer id, RedirectAttributes flash) {
        try {
            catalogoService.cambiarDisponibleAcompanamiento(id);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/carta#acompanamientos";
    }

    /** Cuántas porciones quedan. Vacío = sin límite. */
    @PostMapping("/carta/producto/{id}/stock")
    public String cambiarStock(@PathVariable Integer id,
                               @RequestParam(required = false) Integer stock,
                               RedirectAttributes flash) {
        try {
            String categoria = catalogoService.cambiarStock(id, stock);
            return "redirect:/admin/carta#cat-" + categoria;
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/carta";
        }
    }

    /** Unidades por porción (ej. tequeños = 4). Vacío = no aplica. */
    @PostMapping("/carta/producto/{id}/unidades")
    public String cambiarUnidades(@PathVariable Integer id,
                                  @RequestParam(required = false) Integer unidades,
                                  RedirectAttributes flash) {
        try {
            String categoria = catalogoService.cambiarUnidades(id, unidades);
            flash.addFlashAttribute("ok", "Unidades por porción guardadas.");
            return "redirect:/admin/carta#cat-" + categoria;
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/carta";
        }
    }

    /** Presas que quedan de un plato. Llegan como presa-1=6, presa-2=4... (vacío = sin límite). */
    @PostMapping("/carta/producto/{id}/presas")
    public String cambiarPresas(@PathVariable Integer id,
                                @RequestParam Map<String, String> params,
                                RedirectAttributes flash) {
        try {
            Map<Integer, Integer> stockPorPresa = new LinkedHashMap<>();
            for (Map.Entry<String, String> e : params.entrySet()) {
                if (!e.getKey().startsWith("presa-")) continue;
                Integer presaId = Integer.valueOf(e.getKey().substring("presa-".length()));
                String valor = e.getValue() == null ? "" : e.getValue().trim();
                stockPorPresa.put(presaId, valor.isEmpty() ? null : Integer.valueOf(valor));
            }
            String categoria = catalogoService.cambiarPresas(id, stockPorPresa);
            flash.addFlashAttribute("ok", "Presas guardadas.");
            return "redirect:/admin/carta#cat-" + categoria;
        } catch (NumberFormatException e) {
            flash.addFlashAttribute("error", "Escribe solo números en las presas.");
            return "redirect:/admin/carta";
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/carta";
        }
    }

    @PostMapping("/carta/producto/{id}/lleva-carne")
    public String cambiarLlevaCarne(@PathVariable Integer id, RedirectAttributes flash) {
        try {
            String categoria = catalogoService.cambiarLlevaCarne(id);
            return "redirect:/admin/carta#cat-" + categoria;
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/carta";
        }
    }

    @PostMapping("/carta/producto/{id}/en-carta-publica")
    public String cambiarEnCartaPublica(@PathVariable Integer id, RedirectAttributes flash) {
        try {
            String categoria = catalogoService.cambiarEnCartaPublica(id);
            return "redirect:/admin/carta#cat-" + categoria;
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/carta";
        }
    }

    @PostMapping("/carta/producto/{id}/stock-de")
    public String cambiarStockDe(@PathVariable Integer id, @RequestParam(required = false) Integer fuenteId,
                                 RedirectAttributes flash) {
        try {
            String categoria = catalogoService.cambiarStockDe(id, fuenteId);
            flash.addFlashAttribute("ok", "Guardado.");
            return "redirect:/admin/carta#cat-" + categoria;
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/carta";
        }
    }

    @PostMapping("/carta/producto/{id}/lleva-presa")
    public String cambiarLlevaPresa(@PathVariable Integer id, RedirectAttributes flash) {
        try {
            String categoria = catalogoService.cambiarLlevaPresa(id);
            return "redirect:/admin/carta#cat-" + categoria;
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/carta";
        }
    }

    @PostMapping("/carta/producto/{id}/lleva-acompanamiento")
    public String cambiarLlevaAcompanamiento(@PathVariable Integer id, RedirectAttributes flash) {
        try {
            String categoria = catalogoService.cambiarLlevaAcompanamiento(id);
            return "redirect:/admin/carta#cat-" + categoria;
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/admin/carta";
        }
    }

    @PostMapping("/carta/carne/{id}/disponible")
    public String cambiarDisponibleCarne(@PathVariable Integer id, RedirectAttributes flash) {
        try {
            catalogoService.cambiarDisponibleCarne(id);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/carta#carnes";
    }

    @PostMapping("/carta/carne/{id}/plato")
    public String platoDeCarne(@PathVariable Integer id, @RequestParam(required = false) Integer productoId,
                               RedirectAttributes flash) {
        try {
            catalogoService.cambiarPlatoDeCarne(id, productoId);
            flash.addFlashAttribute("ok", "Guardado.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/carta#carnes";
    }

    @PostMapping("/carta/carne")
    public String agregarCarne(@RequestParam(required = false) String nombre, RedirectAttributes flash) {
        try {
            catalogoService.agregarCarne(nombre);
            flash.addFlashAttribute("ok", "Carne agregada.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/carta#carnes";
    }

    @PostMapping("/carta/menu")
    public String cambiarPreciosMenu(@RequestParam BigDecimal salon,
                                     @RequestParam BigDecimal llevar,
                                     @RequestParam(required = false) BigDecimal extraDoble,
                                     RedirectAttributes flash) {
        try {
            catalogoService.cambiarPreciosMenu(salon, llevar, extraDoble);
            flash.addFlashAttribute("ok", "Precio del menú actualizado.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/carta";
    }

    @PostMapping("/carta/nuevo-dia")
    public String nuevoDia(RedirectAttributes flash) {
        catalogoService.reiniciarMenuDelDia();
        flash.addFlashAttribute("ok", "Entradas y segundos reiniciados. Marca los que hay hoy.");
        return "redirect:/admin/carta";
    }

    // ================= Usuarios =================

    @GetMapping("/usuarios")
    public String usuarios(Model model) {
        if (!model.containsAttribute("form")) {
            model.addAttribute("form", new UsuarioForm());
        }
        model.addAttribute("usuarios", usuarioService.listar());
        model.addAttribute("roles", Rol.values());
        return "admin/usuarios";
    }

    @PostMapping("/usuarios")
    public String crearUsuario(@Valid @ModelAttribute("form") UsuarioForm form,
                               BindingResult result,
                               Model model,
                               RedirectAttributes flash) {
        if (!result.hasErrors()) {
            try {
                usuarioService.crear(form);
                flash.addFlashAttribute("ok", "Usuario \"" + form.getUsername().trim().toLowerCase() + "\" creado.");
                return "redirect:/admin/usuarios";
            } catch (IllegalArgumentException e) {
                result.rejectValue("username", "duplicado", e.getMessage());
            }
        }
        // Si hay errores, vuelve a mostrar la página con lo que escribió
        model.addAttribute("usuarios", usuarioService.listar());
        model.addAttribute("roles", Rol.values());
        return "admin/usuarios";
    }

    @PostMapping("/usuarios/{id}/activo")
    public String cambiarActivo(@PathVariable Integer id, Authentication auth, RedirectAttributes flash) {
        try {
            Usuario u = usuarioService.cambiarActivo(id, auth.getName());
            flash.addFlashAttribute("ok", "Usuario \"" + u.getUsername() + "\" "
                    + (u.getActivo() ? "activado." : "desactivado."));
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/usuarios";
    }

    @PostMapping("/usuarios/{id}/password")
    public String cambiarPassword(@PathVariable Integer id,
                                  @RequestParam String password,
                                  RedirectAttributes flash) {
        try {
            Usuario u = usuarioService.cambiarPassword(id, password);
            flash.addFlashAttribute("ok", "Contraseña de \"" + u.getUsername() + "\" actualizada.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/usuarios";
    }
}
