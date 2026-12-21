package com.restlola.comandas.web;

import com.restlola.comandas.respaldo.RespaldoService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.nio.file.Path;

/** Respaldo de la base de datos (solo admin: /admin/** ya está protegido). */
@Slf4j
@Controller
@RequestMapping("/admin/respaldo")
@RequiredArgsConstructor
public class RespaldoController {

    private final RespaldoService respaldoService;

    @GetMapping
    public String respaldo(Model model) {
        model.addAttribute("archivos", respaldoService.listar());
        model.addAttribute("carpeta", respaldoService.getCarpeta());
        model.addAttribute("horario", respaldoService.getHorario());
        model.addAttribute("conservar", respaldoService.getConservar());
        return "admin/respaldo";
    }

    /** Hace un respaldo ahora y lo guarda en la carpeta del servidor. */
    @PostMapping
    public String guardarAhora(RedirectAttributes flash) {
        try {
            Path archivo = respaldoService.guardarEnCarpeta();
            flash.addFlashAttribute("ok", "Respaldo guardado: " + archivo.getFileName());
        } catch (Exception e) {
            log.error("No se pudo hacer el respaldo", e);
            flash.addFlashAttribute("error", "No se pudo hacer el respaldo: " + e.getMessage());
        }
        return "redirect:/admin/respaldo";
    }

    /** Hace un respaldo ahora y lo descarga directo (no lo guarda en el servidor). */
    @GetMapping("/descargar")
    public void descargarAhora(HttpServletResponse response) throws IOException {
        String nombre = respaldoService.nombreNuevo();
        response.setContentType("application/zip");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(nombre).build().toString());
        respaldoService.escribirZip(response.getOutputStream(), nombre.replace(".zip", ".sql"));
        response.flushBuffer();
    }

    /** Descarga un respaldo guardado. */
    @GetMapping("/archivo/{nombre}")
    public ResponseEntity<Resource> archivo(@PathVariable String nombre) {
        try {
            Path p = respaldoService.archivo(nombre);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment().filename(nombre).build().toString())
                    .contentType(MediaType.parseMediaType("application/zip"))
                    .body(new FileSystemResource(p));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
