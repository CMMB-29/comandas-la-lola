package com.restlola.comandas.web;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Página de salud para el monitor (UptimeRobot), pública y sin datos:
 *  - mantiene despierto el servidor de Render (plan gratis se duerme a los 15 min),
 *  - hace una consulta mínima a MySQL para que Aiven vea actividad,
 *  - si la base no responde, devuelve 503 y el monitor avisa por correo.
 */
@RestController
@RequiredArgsConstructor
public class SaludController {

    private final EntityManager em;

    @GetMapping("/salud")
    public ResponseEntity<String> salud() {
        try {
            em.createNativeQuery("SELECT 1").getSingleResult();
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body("ok");
        } catch (Exception e) {
            return ResponseEntity.status(503).cacheControl(CacheControl.noStore()).body("sin base de datos");
        }
    }
}
