package com.restlola.comandas.web;

import com.restlola.comandas.config.SecurityConfig;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Login y página de inicio (manda a cada usuario a su pantalla). */
@Controller
public class PanelController {

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/")
    public String inicio(Authentication authentication) {
        return "redirect:" + SecurityConfig.destinoSegunRol(authentication);
    }
}
