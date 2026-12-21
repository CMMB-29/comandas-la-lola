package com.restlola.comandas.respaldo;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.ResultSetMetaData;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.Temporal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Respaldo de la base de datos, sin instalar nada extra (no necesita mysqldump).
 * Genera un .zip con un archivo .sql que recrea TODAS las tablas con sus datos.
 *
 *  - Automático: todas las noches (respaldo.cron, por defecto 23:30 hora de Lima).
 *  - Se guardan en la carpeta respaldo.carpeta (por defecto ./respaldos) y se
 *    conservan los últimos respaldo.conservar (por defecto 14).
 *  - El admin también puede descargar uno al momento desde /admin/respaldo.
 */
@Slf4j
@Service
public class RespaldoService {

    /** Nombre de los archivos: la-lola-2026-10-13_2330.zip */
    private static final Pattern NOMBRE_VALIDO = Pattern.compile("la-lola-\\d{4}-\\d{2}-\\d{2}_\\d{4}(-\\d+)?\\.zip");
    private static final DateTimeFormatter SELLO = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int FILAS_POR_INSERT = 200;

    private final JdbcTemplate jdbc;
    /** Todo el respaldo se lee dentro de una sola transacción: una "foto" consistente de la BD. */
    private final TransactionTemplate lectura;
    private final Path carpeta;
    private final int conservar;
    private final String cron;

    public RespaldoService(JdbcTemplate jdbc,
                           PlatformTransactionManager transacciones,
                           @Value("${respaldo.carpeta:respaldos}") String carpeta,
                           @Value("${respaldo.conservar:14}") int conservar,
                           @Value("${respaldo.cron:0 30 23 * * *}") String cron) {
        this.jdbc = jdbc;
        this.lectura = new TransactionTemplate(transacciones);
        this.lectura.setReadOnly(true);
        this.carpeta = Path.of(carpeta).toAbsolutePath().normalize();
        this.conservar = Math.max(1, conservar);
        this.cron = cron;
    }

    // =====================================================
    //  Automático
    // =====================================================

    @Scheduled(cron = "${respaldo.cron:0 30 23 * * *}", zone = "${respaldo.zona:America/Lima}")
    public void respaldoProgramado() {
        try {
            Path archivo = guardarEnCarpeta();
            log.info("Respaldo automático guardado en {}", archivo);
        } catch (Exception e) {
            log.error("No se pudo hacer el respaldo automático", e);
        }
    }

    // =====================================================
    //  Guardar y listar
    // =====================================================

    /** Hace un respaldo, lo guarda en la carpeta y borra los más antiguos. */
    public Path guardarEnCarpeta() throws IOException {
        Files.createDirectories(carpeta);
        String nombre = nombreNuevo();
        Path destino = carpeta.resolve(nombre);
        // Se escribe primero en un temporal: si algo falla, no queda un respaldo a medias
        Path temporal = carpeta.resolve(nombre + ".tmp");
        try (OutputStream out = Files.newOutputStream(temporal)) {
            escribirZip(out, nombre.replace(".zip", ".sql"));
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(temporal);
            throw e;
        }
        Files.move(temporal, destino, StandardCopyOption.REPLACE_EXISTING);
        borrarAntiguos();
        return destino;
    }

    /** Escribe un respaldo nuevo (zip con el .sql adentro). También se usa para la descarga directa. */
    public void escribirZip(OutputStream out, String nombreSql) throws IOException {
        ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8);
        zip.putNextEntry(new ZipEntry(nombreSql));
        Writer w = new OutputStreamWriter(zip, StandardCharsets.UTF_8);
        try {
            lectura.executeWithoutResult(estado -> {
                try {
                    escribirSql(w);
                } catch (IOException e) {
                    throw new IllegalStateException("No se pudo escribir el respaldo", e);
                }
            });
        } catch (IllegalStateException e) {
            if (e.getCause() instanceof IOException io) throw io;
            throw e;
        }
        w.flush();
        zip.closeEntry();
        zip.finish();
    }

    public String nombreNuevo() {
        String base = "la-lola-" + LocalDateTime.now().format(SELLO);
        String nombre = base + ".zip";
        int n = 2;
        while (Files.exists(carpeta.resolve(nombre))) {
            nombre = base + "-" + n++ + ".zip";
        }
        return nombre;
    }

    /** Respaldos guardados, del más nuevo al más antiguo. */
    public List<ArchivoRespaldo> listar() {
        if (!Files.isDirectory(carpeta)) {
            return List.of();
        }
        try (Stream<Path> archivos = Files.list(carpeta)) {
            return archivos
                    .filter(p -> NOMBRE_VALIDO.matcher(p.getFileName().toString()).matches())
                    .map(p -> {
                        try {
                            return new ArchivoRespaldo(p.getFileName().toString(), Files.size(p),
                                    LocalDateTime.ofInstant(Files.getLastModifiedTime(p).toInstant(), java.time.ZoneId.systemDefault()));
                        } catch (IOException e) {
                            return null;
                        }
                    })
                    .filter(a -> a != null)
                    .sorted(Comparator.comparing(ArchivoRespaldo::getNombre).reversed())
                    .toList();
        } catch (IOException e) {
            log.warn("No se pudo leer la carpeta de respaldos {}", carpeta, e);
            return List.of();
        }
    }

    /** Un respaldo guardado, solo si el nombre es válido (evita pedir archivos fuera de la carpeta). */
    public Path archivo(String nombre) {
        if (nombre == null || !NOMBRE_VALIDO.matcher(nombre).matches()) {
            throw new IllegalArgumentException("Ese respaldo no existe.");
        }
        Path p = carpeta.resolve(nombre).normalize();
        if (!p.startsWith(carpeta) || !Files.isRegularFile(p)) {
            throw new IllegalArgumentException("Ese respaldo no existe.");
        }
        return p;
    }

    public String getCarpeta() {
        return carpeta.toString();
    }

    public int getConservar() {
        return conservar;
    }

    /** "todos los días a las 23:30" para los cron de un solo horario diario; si no, el cron tal cual. */
    public String getHorario() {
        String[] c = cron.trim().split("\\s+");
        if (c.length == 6 && c[3].equals("*") && c[4].equals("*") && c[5].equals("*")
                && c[0].matches("\\d+") && c[1].matches("\\d+") && c[2].matches("\\d+")) {
            return "Todos los días a las " + String.format("%02d:%02d", Integer.parseInt(c[2]), Integer.parseInt(c[1]));
        }
        return "Según la regla " + cron;
    }

    private void borrarAntiguos() {
        List<ArchivoRespaldo> todos = listar();
        for (int i = conservar; i < todos.size(); i++) {
            try {
                Files.deleteIfExists(carpeta.resolve(todos.get(i).getNombre()));
            } catch (IOException e) {
                log.warn("No se pudo borrar el respaldo antiguo {}", todos.get(i).getNombre(), e);
            }
        }
    }

    // =====================================================
    //  El archivo .sql
    // =====================================================

    private void escribirSql(Writer w) throws IOException {
        String base = jdbc.queryForObject("select database()", String.class);
        w.write("-- =====================================================\n");
        w.write("-- La Lola · respaldo de la base de datos '" + base + "'\n");
        w.write("-- Hecho el " + LocalDateTime.now().format(FECHA_HORA) + "\n");
        w.write("--\n");
        w.write("-- Para restaurar (BORRA lo que haya en la base elegida y deja todo como estaba):\n");
        w.write("--   MySQL Workbench: elige la base (doble clic), File > Open SQL Script, y ejecuta (rayo).\n");
        w.write("--   Consola: mysql -u root -p " + base + " < este-archivo.sql\n");
        w.write("-- =====================================================\n\n");
        w.write("SET NAMES utf8mb4;\n");
        w.write("SET @OLD_FOREIGN_KEY_CHECKS = @@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS = 0;\n");
        w.write("SET @OLD_SQL_MODE = @@SQL_MODE, SQL_MODE = 'NO_AUTO_VALUE_ON_ZERO';\n\n");

        List<String> tablas = new ArrayList<>(jdbc.query(
                "SHOW FULL TABLES WHERE Table_type = 'BASE TABLE'", (rs, i) -> rs.getString(1)));
        tablas.sort(String::compareTo);

        for (String tabla : tablas) {
            String crear = jdbc.query("SHOW CREATE TABLE `" + tabla + "`", rs -> rs.next() ? rs.getString(2) : null);
            if (crear == null) continue;
            w.write("-- ---------- " + tabla + " ----------\n");
            w.write("DROP TABLE IF EXISTS `" + tabla + "`;\n");
            w.write(crear + ";\n");
            escribirDatos(w, tabla);
            w.write("\n");
        }

        w.write("SET FOREIGN_KEY_CHECKS = @OLD_FOREIGN_KEY_CHECKS;\n");
        w.write("SET SQL_MODE = @OLD_SQL_MODE;\n");
        w.write("-- Fin del respaldo\n");
    }

    private void escribirDatos(Writer w, String tabla) {
        int[] filas = {0};
        StringBuilder columnas = new StringBuilder();
        jdbc.query("SELECT * FROM `" + tabla + "`", rs -> {
            try {
                ResultSetMetaData md = rs.getMetaData();
                int n = md.getColumnCount();
                if (columnas.isEmpty()) {
                    for (int c = 1; c <= n; c++) {
                        if (c > 1) columnas.append(", ");
                        columnas.append('`').append(md.getColumnLabel(c)).append('`');
                    }
                }
                if (filas[0] % FILAS_POR_INSERT == 0) {
                    if (filas[0] > 0) w.write(";\n");
                    w.write("INSERT INTO `" + tabla + "` (" + columnas + ") VALUES\n");
                } else {
                    w.write(",\n");
                }
                w.write("(");
                for (int c = 1; c <= n; c++) {
                    if (c > 1) w.write(", ");
                    w.write(valorSql(rs.getObject(c)));
                }
                w.write(")");
                filas[0]++;
            } catch (IOException e) {
                throw new IllegalStateException("No se pudo escribir el respaldo", e);
            }
        });
        if (filas[0] > 0) {
            try {
                w.write(";\n");
            } catch (IOException e) {
                throw new IllegalStateException("No se pudo escribir el respaldo", e);
            }
        }
    }

    /** Convierte un valor de la BD a texto SQL. */
    static String valorSql(Object v) {
        if (v == null) return "NULL";
        if (v instanceof Boolean b) return b ? "1" : "0";
        if (v instanceof BigDecimal d) return d.toPlainString();
        if (v instanceof Number n) return n.toString();
        if (v instanceof byte[] bytes) return bytes.length == 0 ? "''" : "X'" + HexFormat.of().formatHex(bytes) + "'";
        if (v instanceof java.sql.Timestamp t) return "'" + t.toLocalDateTime().format(FECHA_HORA) + "'";
        if (v instanceof LocalDateTime t) return "'" + t.format(FECHA_HORA) + "'";
        if (v instanceof java.sql.Date d) return "'" + d.toLocalDate() + "'";
        if (v instanceof LocalDate || v instanceof LocalTime || v instanceof java.sql.Time) return "'" + v + "'";
        if (v instanceof Temporal t) return texto(t.toString());
        return texto(v.toString());
    }

    /** Texto entre comillas, escapando lo que MySQL necesita. */
    static String texto(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 2).append('\'');
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '\'' -> sb.append("\\'");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\0' -> sb.append("\\0");
                case '\u001a' -> sb.append("\\Z");
                default -> sb.append(ch);
            }
        }
        return sb.append('\'').toString();
    }
}
