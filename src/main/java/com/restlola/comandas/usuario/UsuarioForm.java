package com.restlola.comandas.usuario;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/** Datos del formulario para crear un usuario. */
@Getter
@Setter
public class UsuarioForm {

    @NotBlank(message = "Escribe el nombre.")
    @Size(max = 80, message = "Máximo 80 caracteres.")
    private String nombre;

    @NotBlank(message = "Escribe el usuario.")
    @Size(min = 3, max = 40, message = "Entre 3 y 40 caracteres.")
    @Pattern(regexp = "[a-zA-Z0-9._]*", message = "Solo letras, números, punto o guion bajo (sin espacios).")
    private String username;

    @NotBlank(message = "Escribe la contraseña.")
    @Size(min = 6, max = 72, message = "Mínimo 6 caracteres.")
    private String password;

    @NotNull(message = "Elige el rol.")
    private Rol rol;
}
