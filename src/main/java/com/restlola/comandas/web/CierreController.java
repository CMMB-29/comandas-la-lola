package com.restlola.comandas.web;

import com.restlola.comandas.caja.CierreCaja;
import com.restlola.comandas.caja.CierreCajaService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Cierre de caja diario y gastos. Lo usan caja y admin (/caja/** ya está protegido). */
@Controller
@RequestMapping("/caja/cierre")
@RequiredArgsConstructor
public class CierreController {

    private final CierreCajaService cierreService;

    @GetMapping
    public String cierre(@RequestParam(required = false)
                         @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
                         Model model) {
        LocalDate dia = fecha != null && !fecha.isAfter(LocalDate.now()) ? fecha : LocalDate.now();
        model.addAttribute("r", cierreService.resumen(dia));
        model.addAttribute("ultimos", cierreService.ultimosCierres(30));
        return "caja/cierre";
    }

    @PostMapping("/gasto")
    public String agregarGasto(@RequestParam(required = false) String descripcion,
                               @RequestParam(required = false) BigDecimal monto,
                               Authentication auth, RedirectAttributes flash) {
        try {
            cierreService.agregarGasto(descripcion, monto, auth.getName());
            flash.addFlashAttribute("ok", "Gasto registrado.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/caja/cierre#gastos";
    }

    @PostMapping("/gasto/{id}/eliminar")
    public String eliminarGasto(@PathVariable Integer id, RedirectAttributes flash) {
        try {
            cierreService.eliminarGasto(id);
            flash.addFlashAttribute("ok", "Gasto quitado.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/caja/cierre#gastos";
    }

    @PostMapping
    public String cerrar(@RequestParam(required = false) BigDecimal fondoInicial,
                         @RequestParam(required = false) BigDecimal contado,
                         @RequestParam(required = false) String observacion,
                         Authentication auth, RedirectAttributes flash) {
        try {
            CierreCaja c = cierreService.cerrar(fondoInicial, contado, observacion, auth.getName());
            int signo = c.getDiferencia().signum();
            String detalle = signo == 0 ? "La caja cuadra exacto."
                    : (signo > 0 ? "Sobran S/ " + c.getDiferencia() + "."
                                 : "Faltan S/ " + c.getDiferencia().negate() + ".");
            flash.addFlashAttribute("ok", "Caja cerrada. " + detalle);
            if (signo == 0) flash.addFlashAttribute("celebrar", true);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/caja/cierre";
    }
}
