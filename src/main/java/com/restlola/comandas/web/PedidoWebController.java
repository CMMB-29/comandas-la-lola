package com.restlola.comandas.web;

import com.restlola.comandas.pedido.Pedido;
import com.restlola.comandas.pedido.PedidoWebService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Pedidos que llegan de la carta pública: el mozo (o la caja) los acepta o los rechaza. */
@Controller
@RequestMapping("/caja/web")
@RequiredArgsConstructor
public class PedidoWebController {

    private final PedidoWebService pedidoWebService;

    /** Cuántos hay por confirmar (para el aviso que se ve en todas las pantallas). */
    @GetMapping("/pendientes")
    @ResponseBody
    public ResponseEntity<String> pendientes() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(String.valueOf(pedidoWebService.cuantosPendientes()));
    }

    @PostMapping("/{id}/aceptar")
    public String aceptar(@PathVariable Integer id, Authentication auth, RedirectAttributes flash) {
        try {
            Pedido p = pedidoWebService.aceptar(id, auth.getName());
            flash.addFlashAttribute("ok", "Pedido web aceptado: ya está en cocina (" + (p.getCliente() == null ? "#" + p.getId() : p.getCliente()) + ").");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", "No se pudo aceptar: " + e.getMessage());
        }
        return "redirect:/mozo/mesas";
    }

    @PostMapping("/{id}/rechazar")
    public String rechazar(@PathVariable Integer id, @RequestParam(required = false) String motivo,
                           Authentication auth, RedirectAttributes flash) {
        try {
            pedidoWebService.rechazar(id, motivo, auth.getName());
            flash.addFlashAttribute("ok", "Pedido web rechazado. El cliente ve el motivo en su pantalla.");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/mozo/mesas";
    }
}
