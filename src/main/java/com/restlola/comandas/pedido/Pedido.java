package com.restlola.comandas.pedido;

import com.restlola.comandas.mesa.Mesa;
import com.restlola.comandas.usuario.Usuario;
import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "pedido")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
public class Pedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TipoPedido tipo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "mesa_id")
    private Mesa mesa;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(length = 80)
    private String cliente;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private EstadoPedido estado;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal total;

    @Column(length = 255)
    private String observacion;

    /** Delivery que se cobra aparte en un pedido para llevar (0 = recoge el cliente). */
    @Column(name = "costo_delivery", nullable = false, precision = 10, scale = 2)
    private BigDecimal costoDelivery = BigDecimal.ZERO;

    @Column(name = "creado_en", insertable = false, updatable = false)
    private LocalDateTime creadoEn;

    @Column(name = "cerrado_en")
    private LocalDateTime cerradoEn;

    // ---------- Ayudas para las pantallas (no son columnas) ----------

    /** Día en que se hizo el pedido, "2026-11-11" (para filtrar por día). */
    public String getDiaCreado() {
        return (creadoEn != null ? creadoEn.toLocalDate() : java.time.LocalDate.now()).toString();
    }

    /** "Hoy 1:35 pm", "Ayer 8:10 pm" o "lun 9 nov 12:30 pm". */
    public String getCuandoCreado() {
        return creadoEn != null ? FechaCorta.diaYHora(creadoEn) : "Hoy";
    }

    /** Se hizo otro día (se quedó sin cobrar). */
    public boolean isDeOtroDia() {
        return creadoEn != null && !creadoEn.toLocalDate().equals(java.time.LocalDate.now());
    }
}