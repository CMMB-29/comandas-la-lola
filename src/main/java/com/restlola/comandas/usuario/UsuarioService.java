package com.restlola.comandas.usuario;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional(readOnly = true)
    public List<Usuario> listar() {
        return usuarioRepository.findAll(Sort.by("rol", "nombre"));
    }

    @Transactional(readOnly = true)
    public long contarActivos() {
        return usuarioRepository.findAll().stream().filter(Usuario::getActivo).count();
    }

    public void crear(UsuarioForm form) {
        String username = form.getUsername().trim().toLowerCase();
        if (usuarioRepository.findByUsername(username).isPresent()) {
            throw new IllegalArgumentException("Ya existe un usuario llamado \"" + username + "\".");
        }

        Usuario u = new Usuario();
        u.setNombre(form.getNombre().trim());
        u.setUsername(username);
        u.setPasswordHash(passwordEncoder.encode(form.getPassword()));
        u.setRol(form.getRol());
        u.setActivo(true);
        usuarioRepository.save(u);
    }

    /** Activa o desactiva un usuario. No permite desactivarse a uno mismo. */
    public Usuario cambiarActivo(Integer id, String usernameActual) {
        Usuario u = buscar(id);
        if (u.getUsername().equals(usernameActual)) {
            throw new IllegalArgumentException("No puedes desactivar tu propio usuario.");
        }
        u.setActivo(!u.getActivo());
        return u;
    }

    public Usuario cambiarPassword(Integer id, String nueva) {
        if (nueva == null || nueva.length() < 6 || nueva.length() > 72) {
            throw new IllegalArgumentException("La contraseña debe tener entre 6 y 72 caracteres.");
        }
        Usuario u = buscar(id);
        u.setPasswordHash(passwordEncoder.encode(nueva));
        return u;
    }

    private Usuario buscar(Integer id) {
        return usuarioRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("El usuario no existe."));
    }
}
