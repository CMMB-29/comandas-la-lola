package com.restlola.comandas.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/login", "/css/**", "/js/**", "/img/**",
                                 "/manifest.json", "/sw.js", "/offline.html", "/salud", "/carta", "/carta/**").permitAll()
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .requestMatchers("/mozo/**").hasAnyRole("MOZO", "ADMIN")
                .requestMatchers("/cocina/**").hasAnyRole("COCINA", "ADMIN")
                // El mozo también cobra en la mesa; el cierre de caja y anular pedidos quedan para caja y admin
                .requestMatchers("/caja/cierre/**", "/caja/pedido/*/anular").hasAnyRole("CAJA", "ADMIN")
                .requestMatchers("/caja/**").hasAnyRole("CAJA", "MOZO", "ADMIN")
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/login")
                .successHandler(redireccionPorRol())
                .permitAll()
            )
            .logout(logout -> logout
                .logoutSuccessUrl("/login?logout")
                .permitAll()
            );

        return http.build();
    }

    /** Después del login, manda a cada usuario a su pantalla. */
    @Bean
    public AuthenticationSuccessHandler redireccionPorRol() {
        return (request, response, authentication) ->
                response.sendRedirect(destinoSegunRol(authentication));
    }

    public static String destinoSegunRol(Authentication authentication) {
        // Busca el permiso que empieza con "ROLE_" (Spring Security 7 agrega otros, como FACTOR_PASSWORD)
        String rol = authentication.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .filter(a -> a.startsWith("ROLE_"))
                .findFirst()
                .orElse("");
        return switch (rol) {
            case "ROLE_ADMIN"  -> "/admin/dashboard";
            case "ROLE_MOZO"   -> "/mozo/mesas";
            case "ROLE_COCINA" -> "/cocina/kds";
            case "ROLE_CAJA"   -> "/caja";
            default            -> "/login?error";
        };
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
