package com.restlola.comandas.web;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Datos que necesitan todas las pantallas (para el encabezado). */
@ControllerAdvice
public class DatosComunes {

    @ModelAttribute("usuarioActual")
    public String usuarioActual(Authentication auth) {
        return auth != null ? auth.getName() : "";
    }

    /** ADMIN, MOZO, COCINA o CAJA (vacío si no inició sesión). */
    @ModelAttribute("rolActual")
    public String rolActual(Authentication auth) {
        if (auth == null) {
            return "";
        }
        return auth.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.substring("ROLE_".length()))
                .findFirst()
                .orElse("");
    }
}
