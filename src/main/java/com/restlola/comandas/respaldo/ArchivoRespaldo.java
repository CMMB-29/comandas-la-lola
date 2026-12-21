package com.restlola.comandas.respaldo;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;

/** Un archivo de respaldo guardado en la carpeta. */
@Getter
@AllArgsConstructor
public class ArchivoRespaldo {

    private String nombre;
    private long bytes;
    private LocalDateTime fecha;

    /** "84 KB", "1.3 MB" */
    public String getTamano() {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return Math.round(bytes / 1024.0) + " KB";
        return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
