package com.restlola.comandas.web;

import com.restlola.comandas.pago.CajaService;
import com.restlola.comandas.pago.CuentaCaja;
import com.restlola.comandas.pago.MetodoPago;
import com.restlola.comandas.pedido.PedidoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

@Controller
@RequestMapping("/caja")
@RequiredArgsConstructor
public class CajaController {

    private final CajaService cajaService;
    private final PedidoService pedidoService;

    @GetMapping({"", "/"})
    public String caja(Model model) {
        cargarCaja(model);
        return "caja/caja";
    }

    /** Solo el bloque de cuentas, para refrescar en tiempo real. */
    @GetMapping("/lista")
    public String cajaLista(Model model) {
        cargarCaja(model);
        return "caja/caja :: lista";
    }

    @GetMapping("/pedido/{id}")
    public String cuenta(@PathVariable Integer id, Model model, RedirectAttributes flash) {
        try {
            CuentaCaja cuenta = cajaService.cuenta(id);
            model.addAttribute("cuenta", cuenta);
            model.addAttribute("lineas", pedidoService.lineas(id));
            model.addAttribute("pagos", cajaService.pagos(id));
            model.addAttribute("metodos", MetodoPago.values());
            return "caja/pedido";
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/caja";
        }
    }

    @PostMapping("/pedido/{id}/pago")
    public String pagar(@PathVariable Integer id,
                        @RequestParam(required = false) BigDecimal monto,
                        @RequestParam(required = false) MetodoPago metodo,
                        @RequestParam(defaultValue = "caja") String volver,
                        @RequestParam(defaultValue = "false") boolean todo,
                        Authentication auth, RedirectAttributes flash) {
        // Cobrando desde el pedido del mozo: al pagar todo vuelve a Mesas; si falta, se queda en el pedido
        boolean desdeMozo = "mozo".equals(volver);
        try {
            CajaService.Resultado r;
            String mensaje;
            if (todo) {
                // Botón "Cobrar" del pedido: se cobra todo lo que falta, sin más pasos
                BigDecimal cobrado = cajaService.cobrarTodo(id);
                r = new CajaService.Resultado(BigDecimal.ZERO, true);
                mensaje = "Cuenta pagada: S/ " + cobrado + ". Mesa liberada.";
            } else {
                r = cajaService.registrarPago(id, monto, metodo);
                mensaje = r.cuentaCerrada() ? "Cuenta pagada. Mesa liberada." : "Pago registrado.";
            }
            if (r.vuelto().signum() > 0) {
                mensaje += " Vuelto: S/ " + r.vuelto();
            }
            flash.addFlashAttribute("ok", mensaje);
            if (r.cuentaCerrada()) {
                flash.addFlashAttribute("celebrar", true);   // confeti en la pantalla siguiente
                // El mozo vuelve a sus mesas; la caja, a la lista de cuentas
                return desdeMozo || esMozo(auth) ? "redirect:/mozo/mesas" : "redirect:/caja";
            }
            return desdeMozo ? "redirect:/mozo/pedido/" + id : "redirect:/caja/pedido/" + id;
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return desdeMozo ? "redirect:/mozo/pedido/" + id : "redirect:/caja/pedido/" + id;
        }
    }

    /**
     * Cobro rápido: el mozo desliza la mesa en "Mesas" y se cobra todo lo que falta.
     * Responde texto (lo cobrado o el error) porque lo llama la página por detrás.
     */
    @PostMapping("/pedido/{id}/cobrar-todo")
    @ResponseBody
    public ResponseEntity<String> cobrarTodo(@PathVariable Integer id) {
        MediaType texto = new MediaType("text", "plain", StandardCharsets.UTF_8);
        try {
            BigDecimal cobrado = cajaService.cobrarTodo(id);
            return ResponseEntity.ok().contentType(texto).body(cobrado.toPlainString());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().contentType(texto).body(e.getMessage());
        }
    }

    /** Cambia el monto del delivery. Lo usan el mozo y la caja; "volver" dice a qué pantalla regresar. */
    @PostMapping("/pedido/{id}/delivery")
    public String delivery(@PathVariable Integer id,
                           @RequestParam(required = false) BigDecimal monto,
                           @RequestParam(defaultValue = "caja") String volver,
                           RedirectAttributes flash) {
        try {
            pedidoService.cambiarDelivery(id, monto);
            flash.addFlashAttribute("ok", monto == null || monto.signum() == 0
                    ? "Sin delivery: lo recoge el cliente." : "Delivery guardado: S/ " + monto.setScale(2, java.math.RoundingMode.HALF_UP) + ".");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "mozo".equals(volver) ? "redirect:/mozo/pedido/" + id : "redirect:/caja/pedido/" + id;
    }

    @PostMapping("/pedido/{id}/anular")
    public String anular(@PathVariable Integer id, RedirectAttributes flash) {
        try {
            cajaService.anular(id);
            flash.addFlashAttribute("ok", "Pedido anulado.");
            return "redirect:/caja";
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/caja/pedido/" + id;
        }
    }

    private static boolean esMozo(Authentication auth) {
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_MOZO".equals(a.getAuthority()));
    }

    private void cargarCaja(Model model) {
        model.addAttribute("cuentas", cajaService.cuentasAbiertas());
        model.addAttribute("cerrados", cajaService.cerradosHoy());
    }
}
