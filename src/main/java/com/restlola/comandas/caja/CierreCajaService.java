package com.restlola.comandas.caja;

import com.restlola.comandas.reporte.ReporteService;
import com.restlola.comandas.reporte.ResumenVentasDto;
import com.restlola.comandas.usuario.Usuario;
import com.restlola.comandas.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class CierreCajaService {

    private static final BigDecimal MAXIMO = new BigDecimal("99999.99");

    private final GastoRepository gastoRepository;
    private final CierreCajaRepository cierreRepository;
    private final UsuarioRepository usuarioRepository;
    private final ReporteService reporteService;

    // ---------- Consultas ----------

    @Transactional(readOnly = true)
    public ResumenCierre resumen(LocalDate fecha) {
        ResumenVentasDto v = reporteService.obtenerResumenDelDia(fecha);
        List<Gasto> gastos = gastoRepository.findDelDia(fecha);
        BigDecimal totalGastos = gastos.stream().map(Gasto::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ResumenCierre(
                fecha,
                fecha.equals(LocalDate.now()),
                v.getCantidadPedidos(),
                v.getTotalVendido(),
                v.getTotalEfectivo(),
                v.getTotalYape(),
                v.getTotalPlin(),
                v.getTotalTarjeta(),
                gastos,
                totalGastos,
                cierreRepository.findDelDia(fecha).orElse(null));
    }

    /** Cierres de los últimos días, del más reciente al más antiguo. */
    @Transactional(readOnly = true)
    public List<CierreCaja> ultimosCierres(int dias) {
        LocalDate hoy = LocalDate.now();
        return cierreRepository.findEntre(hoy.minusDays(dias), hoy);
    }

    // ---------- Gastos ----------

    public void agregarGasto(String descripcion, BigDecimal monto, String username) {
        String desc = descripcion == null ? "" : descripcion.trim();
        if (desc.isEmpty() || desc.length() > 120) {
            throw new IllegalArgumentException("Escribe en qué se gastó (máximo 120 letras).");
        }
        Gasto g = new Gasto();
        g.setFecha(LocalDate.now());
        g.setDescripcion(desc);
        g.setMonto(validarMonto(monto, "El monto del gasto", false));
        g.setUsuario(usuario(username));
        gastoRepository.save(g);
    }

    /** Solo se pueden quitar gastos de hoy. */
    public void eliminarGasto(Integer id) {
        Gasto g = gastoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("El gasto no existe."));
        if (!g.getFecha().equals(LocalDate.now())) {
            throw new IllegalArgumentException("Solo se pueden quitar gastos de hoy.");
        }
        gastoRepository.delete(g);
    }

    // ---------- Cierre ----------

    /**
     * Cierra la caja de hoy. Si ya estaba cerrada, se vuelve a cerrar con los datos nuevos
     * (por ejemplo, si llegó una venta después del primer cierre).
     */
    public CierreCaja cerrar(BigDecimal fondoInicial, BigDecimal contado, String observacion, String username) {
        LocalDate hoy = LocalDate.now();
        ResumenCierre r = resumen(hoy);
        BigDecimal fondo = fondoInicial == null ? BigDecimal.ZERO : validarMonto(fondoInicial, "El fondo inicial", true);
        BigDecimal cont = validarMonto(contado, "El efectivo contado", true);
        BigDecimal esperado = fondo.add(r.getEfectivoNeto());

        CierreCaja c = cierreRepository.findDelDia(hoy).orElseGet(CierreCaja::new);
        c.setFecha(hoy);
        c.setFondoInicial(fondo);
        c.setVentasEfectivo(r.getVentasEfectivo());
        c.setVentasDigitales(r.getVentasDigitales());
        c.setGastos(r.getTotalGastos());
        c.setEsperado(esperado);
        c.setContado(cont);
        c.setDiferencia(cont.subtract(esperado));
        String obs = observacion == null ? "" : observacion.trim();
        c.setObservacion(obs.isEmpty() ? null : (obs.length() > 255 ? obs.substring(0, 255) : obs));
        c.setUsuario(usuario(username));
        c.setCerradoEn(LocalDateTime.now());
        return cierreRepository.save(c);
    }

    // ---------- Auxiliares ----------

    private Usuario usuario(String username) {
        return usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));
    }

    private BigDecimal validarMonto(BigDecimal monto, String que, boolean permiteCero) {
        if (monto == null) {
            throw new IllegalArgumentException(que + " es obligatorio.");
        }
        boolean invalido = permiteCero ? monto.signum() < 0 : monto.signum() <= 0;
        if (invalido || monto.compareTo(MAXIMO) > 0) {
            throw new IllegalArgumentException(que + (permiteCero ? " no puede ser negativo." : " debe ser mayor a cero."));
        }
        return monto.setScale(2, RoundingMode.HALF_UP);
    }
}
