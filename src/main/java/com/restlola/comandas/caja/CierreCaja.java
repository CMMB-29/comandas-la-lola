package com.restlola.comandas.caja;

import com.restlola.comandas.usuario.Usuario;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Cierre de caja de un día: efectivo que debería haber vs. el que se contó. */
@Entity
@Table(name = "cierre_caja")
@Getter @Setter
@NoArgsConstructor
public class CierreCaja {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, unique = true)
    private LocalDate fecha;

    @Column(name = "fondo_inicial", nullable = false, precision = 10, scale = 2)
    private BigDecimal fondoInicial;

    @Column(name = "ventas_efectivo", nullable = false, precision = 10, scale = 2)
    private BigDecimal ventasEfectivo;

    @Column(name = "ventas_digitales", nullable = false, precision = 10, scale = 2)
    private BigDecimal ventasDigitales;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal gastos;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal esperado;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal contado;

    /** contado - esperado: positivo sobra, negativo falta. */
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal diferencia;

    @Column(length = 255)
    private String observacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(name = "cerrado_en", nullable = false)
    private LocalDateTime cerradoEn;
}
