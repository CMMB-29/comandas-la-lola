package com.restlola.comandas.pedido;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

/** Un pedido que el cliente hizo desde la carta pública y que el mozo todavía tiene que aceptar. */
@Entity
@Table(name = "pedido_web")
@Getter @Setter
@NoArgsConstructor
public class PedidoWeb {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String ACEPTADO = "ACEPTADO";
    public static final String RECHAZADO = "RECHAZADO";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 8)
    private String codigo;

    @Column(nullable = false, length = 60)
    private String cliente;

    @Column(nullable = false, length = 15)
    private String telefono;

    /** RECOJO o DELIVERY */
    @Column(nullable = false, length = 10)
    private String entrega;

    @Column(length = 150)
    private String direccion;

    /** Distrito del delivery (obligatorio cuando es delivery). */
    @Column(length = 60)
    private String distrito;

    @Column(length = 30)
    private String hora;

    @Column(length = 150)
    private String nota;

    /** Lo pedido con sus ids, una línea por plato (ver PedidoWebService). */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String detalle;

    /** Lo pedido escrito como sale en la comanda, una línea por plato. */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String resumen;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal total;

    @Column(nullable = false, precision = 8, scale = 2)
    private BigDecimal delivery = BigDecimal.ZERO;

    @Column(nullable = false, length = 10)
    private String estado = PENDIENTE;

    @Column(length = 150)
    private String motivo;

    @Column(name = "pedido_id")
    private Integer pedidoId;

    @Column(length = 45)
    private String ip;

    @Column(name = "creado_en", insertable = false, updatable = false)
    private LocalDateTime creadoEn;

    @Column(name = "atendido_en")
    private LocalDateTime atendidoEn;

    @Column(name = "atendido_por", length = 50)
    private String atendidoPor;

    // ---------- Para las pantallas ----------

    /** "Jr. Lima 123 (San Juan)": la dirección con su distrito. */
    public String getDireccionCompleta() {
        if (direccion == null) return null;
        return distrito == null ? direccion : direccion + " (" + distrito + ")";
    }

    public boolean isEsDelivery() {
        return "DELIVERY".equals(entrega);
    }

    public List<String> getLineas() {
        return resumen == null ? List.of() : Arrays.stream(resumen.split("\n")).filter(s -> !s.isBlank()).toList();
    }

    /** Minutos desde que llegó. */
    public long getMinutos() {
        return creadoEn == null ? 0 : java.time.Duration.between(creadoEn, LocalDateTime.now()).toMinutes();
    }

    /** "51987654321" → "987 654 321" para leerlo fácil. */
    public String getTelefonoBonito() {
        String t = telefono == null ? "" : telefono;
        if (t.startsWith("51") && t.length() == 11) t = t.substring(2);
        return t.length() == 9 ? t.substring(0, 3) + " " + t.substring(3, 6) + " " + t.substring(6) : t;
    }

    /** Para el enlace de WhatsApp: con código de país. */
    public String getTelefonoWhatsapp() {
        String t = telefono == null ? "" : telefono;
        return t.length() == 9 ? "51" + t : t;
    }
}
