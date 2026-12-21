package com.restlola.comandas.web;

import com.restlola.comandas.pedido.PedidoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/cocina")
@RequiredArgsConstructor
public class CocinaController {

    private final PedidoService pedidoService;

    @GetMapping({"", "/", "/kds"})
    public String kds(Model model) {
        model.addAttribute("tickets", pedidoService.ticketsCocina());
        model.addAttribute("minAtencion", com.restlola.comandas.pedido.TicketCocina.MINUTOS_ATENCION);
        model.addAttribute("minDemora", com.restlola.comandas.pedido.TicketCocina.MINUTOS_DEMORA);
        return "cocina/kds";
    }

    /** Solo los tickets, para refrescar en tiempo real. */
    @GetMapping("/kds/lista")
    public String kdsLista(Model model) {
        model.addAttribute("tickets", pedidoService.ticketsCocina());
        model.addAttribute("minAtencion", com.restlola.comandas.pedido.TicketCocina.MINUTOS_ATENCION);
        model.addAttribute("minDemora", com.restlola.comandas.pedido.TicketCocina.MINUTOS_DEMORA);
        return "cocina/kds :: lista";
    }

    @PostMapping("/detalle/{id}/avanzar")
    public String avanzar(@PathVariable Integer id, RedirectAttributes flash) {
        try {
            pedidoService.avanzarEnCocina(id);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/cocina/kds";
    }

    @PostMapping("/detalle/{id}/entrada-lista")
    public String entradaLista(@PathVariable Integer id, RedirectAttributes flash) {
        try {
            pedidoService.cambiarEntradaLista(id);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/cocina/kds";
    }

    /** Fila agrupada: "ids" trae las líneas iguales separadas por coma (12,15,18). */
    @PostMapping("/detalles/avanzar")
    public String avanzarVarias(@RequestParam List<Integer> ids, RedirectAttributes flash) {
        try {
            pedidoService.avanzarVarias(ids);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/cocina/kds";
    }

    @PostMapping("/detalles/entrada-lista")
    public String entradaListaVarias(@RequestParam List<Integer> ids, RedirectAttributes flash) {
        try {
            pedidoService.cambiarEntradaLista(ids);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/cocina/kds";
    }

    @PostMapping("/pedido/{id}/listo")
    public String todoListo(@PathVariable Integer id, RedirectAttributes flash) {
        try {
            pedidoService.todoListo(id);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/cocina/kds";
    }
}
