package com.restlola.comandas.reporte;

import com.restlola.comandas.caja.Gasto;
import com.restlola.comandas.caja.GastoRepository;
import com.restlola.comandas.pago.MetodoPago;
import com.restlola.comandas.pago.PagoRepository;
import com.restlola.comandas.pedido.EstadoDetalle;
import com.restlola.comandas.pedido.EstadoPedido;
import com.restlola.comandas.pedido.PedidoDetalleRepository;
import com.restlola.comandas.pedido.PedidoRepository;
import com.restlola.comandas.pedido.TipoLinea;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Reportes de ventas. Se cuenta un pedido el día en que se terminó de pagar. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ReporteService {

    private final PedidoRepository pedidoRepository;
    private final PagoRepository pagoRepository;
    private final PedidoDetalleRepository detalleRepository;
    private final GastoRepository gastoRepository;

    /** Rango máximo de un reporte (un año). */
    public static final int MAXIMO_DIAS = 366;
    private static final Locale PERU = Locale.forLanguageTag("es-PE");
    /** Categorías que cuentan como "plato" para el plato más vendido. */
    private static final Set<String> CATEGORIAS_PLATO = Set.of("SEGUNDO", "CARTA");

    public ResumenVentasDto obtenerResumenDelDia(LocalDate fecha) {
        LocalDateTime inicio = inicio(fecha);
        LocalDateTime fin = fin(fecha);

        Object[] resumen = pedidoRepository.resumenEntre(EstadoPedido.PAGADO, inicio, fin).get(0);
        long cantidad = ((Number) resumen[0]).longValue();
        BigDecimal total = aBigDecimal(resumen[1]);

        Map<MetodoPago, BigDecimal> porMetodo = new EnumMap<>(MetodoPago.class);
        for (Object[] fila : pagoRepository.totalesPorMetodo(EstadoPedido.PAGADO, inicio, fin)) {
            porMetodo.put((MetodoPago) fila[0], aBigDecimal(fila[1]));
        }

        return new ResumenVentasDto(
                cantidad,
                total,
                porMetodo.getOrDefault(MetodoPago.EFECTIVO, BigDecimal.ZERO),
                porMetodo.getOrDefault(MetodoPago.YAPE, BigDecimal.ZERO),
                porMetodo.getOrDefault(MetodoPago.PLIN, BigDecimal.ZERO),
                porMetodo.getOrDefault(MetodoPago.TARJETA, BigDecimal.ZERO));
    }

    public List<ProductoVendidoDto> masVendidos(LocalDate fecha) {
        return detalleRepository.masVendidos(EstadoPedido.PAGADO, EstadoDetalle.ANULADO, inicio(fecha), fin(fecha))
                .stream()
                .map(fila -> {
                    String nombre = (String) fila[0];
                    if (fila[1] == TipoLinea.MENU) {
                        nombre = "Menú · " + nombre;
                    }
                    return new ProductoVendidoDto(nombre, ((Number) fila[2]).longValue(), aBigDecimal(fila[3]));
                })
                .toList();
    }

    // =====================================================
    //  Reporte por rango de fechas
    // =====================================================

    /** Hoy, Ayer, Esta semana, Semana pasada, Este mes, Mes pasado. */
    public List<RangoRapido> rangosRapidos() {
        LocalDate hoy = LocalDate.now();
        LocalDate lunes = hoy.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate primeroMes = hoy.withDayOfMonth(1);
        LocalDate primeroMesPasado = primeroMes.minusMonths(1);
        return List.of(
                new RangoRapido("Hoy", hoy, hoy),
                new RangoRapido("Ayer", hoy.minusDays(1), hoy.minusDays(1)),
                new RangoRapido("Esta semana", lunes, hoy),
                new RangoRapido("Semana pasada", lunes.minusWeeks(1), lunes.minusDays(1)),
                new RangoRapido("Este mes", primeroMes, hoy),
                new RangoRapido("Mes pasado", primeroMesPasado, primeroMes.minusDays(1)));
    }

    public ReporteRango reporte(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null) {
            throw new IllegalArgumentException("Elige desde qué día y hasta qué día.");
        }
        if (hasta.isBefore(desde)) {
            LocalDate t = desde; desde = hasta; hasta = t;
        }
        if (ChronoUnit.DAYS.between(desde, hasta) + 1 > MAXIMO_DIAS) {
            throw new IllegalArgumentException("El rango puede ser de hasta " + MAXIMO_DIAS + " días.");
        }
        LocalDateTime inicio = inicio(desde);
        LocalDateTime fin = fin(hasta);

        // Un acumulador por cada día del rango (también los días sin ventas)
        TreeMap<LocalDate, Acumulado> dias = new TreeMap<>();
        for (LocalDate d = desde; !d.isAfter(hasta); d = d.plusDays(1)) {
            dias.put(d, new Acumulado());
        }

        long cuentas = 0;
        BigDecimal total = BigDecimal.ZERO;
        for (Object[] fila : pedidoRepository.cerradosEntre(EstadoPedido.PAGADO, inicio, fin)) {
            Acumulado a = dias.get(((LocalDateTime) fila[0]).toLocalDate());
            BigDecimal monto = aBigDecimal(fila[1]);
            a.cuentas++;
            a.total = a.total.add(monto);
            cuentas++;
            total = total.add(monto);
        }

        Map<MetodoPago, BigDecimal> porMetodo = new EnumMap<>(MetodoPago.class);
        for (Object[] fila : pagoRepository.pagosEntre(EstadoPedido.PAGADO, inicio, fin)) {
            Acumulado a = dias.get(((LocalDateTime) fila[0]).toLocalDate());
            MetodoPago metodo = (MetodoPago) fila[1];
            BigDecimal monto = aBigDecimal(fila[2]);
            porMetodo.merge(metodo, monto, BigDecimal::add);
            if (metodo == MetodoPago.EFECTIVO) a.efectivo = a.efectivo.add(monto);
            else a.digital = a.digital.add(monto);
        }

        Map<String, Vendido> ranking = new HashMap<>();
        Map<DayOfWeek, Map<String, Vendido>> porDiaSemana = new EnumMap<>(DayOfWeek.class);
        Map<DayOfWeek, Set<LocalDate>> fechasPorDiaSemana = new EnumMap<>(DayOfWeek.class);
        for (Object[] fila : detalleRepository.lineasEntre(EstadoPedido.PAGADO, EstadoDetalle.ANULADO, inicio, fin)) {
            LocalDate fecha = ((LocalDateTime) fila[0]).toLocalDate();
            String nombre = (String) fila[1];
            String etiqueta = fila[2] == TipoLinea.MENU ? "Menú · " + nombre : nombre;
            boolean esPlato = CATEGORIAS_PLATO.contains((String) fila[3]);
            long cantidad = ((Number) fila[4]).longValue();
            BigDecimal subtotal = aBigDecimal(fila[5]);

            Acumulado a = dias.get(fecha);
            sumar(a.productos, etiqueta, cantidad, subtotal);
            sumar(ranking, etiqueta, cantidad, subtotal);
            if (esPlato) {
                // Para "qué plato sale más" se junta el menú y el plato suelto
                sumar(a.platos, nombre, cantidad, subtotal);
                DayOfWeek dia = fecha.getDayOfWeek();
                sumar(porDiaSemana.computeIfAbsent(dia, k -> new HashMap<>()), nombre, cantidad, subtotal);
                fechasPorDiaSemana.computeIfAbsent(dia, k -> new HashSet<>()).add(fecha);
            }
        }

        List<Gasto> gastos = gastoRepository.findEntre(desde, hasta);
        BigDecimal totalGastos = BigDecimal.ZERO;
        for (Gasto g : gastos) {
            Acumulado a = dias.get(g.getFecha());
            if (a != null) a.gastos = a.gastos.add(g.getMonto());
            totalGastos = totalGastos.add(g.getMonto());
        }

        List<VentaDia> porDia = new ArrayList<>();
        dias.forEach((fecha, a) -> {
            List<ProductoVendidoDto> platos = ordenar(a.platos);
            ProductoVendidoDto top = platos.isEmpty() ? null : platos.get(0);
            porDia.add(new VentaDia(fecha, nombreDia(fecha.getDayOfWeek()), a.cuentas, a.total, a.efectivo,
                    a.digital, a.gastos, top != null ? top.getProductoNombre() : null,
                    top != null ? top.getCantidadVendida() : 0, ordenar(a.productos)));
        });

        List<PlatosDiaSemana> semana = new ArrayList<>();
        for (DayOfWeek dia : DayOfWeek.values()) {
            Map<String, Vendido> platos = porDiaSemana.get(dia);
            if (platos == null) continue;
            List<ProductoVendidoDto> top = ordenar(platos);
            semana.add(new PlatosDiaSemana(nombreDia(dia), fechasPorDiaSemana.get(dia).size(),
                    top.subList(0, Math.min(3, top.size()))));
        }

        return new ReporteRango(desde, hasta, cuentas, total,
                porMetodo.getOrDefault(MetodoPago.EFECTIVO, BigDecimal.ZERO),
                porMetodo.getOrDefault(MetodoPago.YAPE, BigDecimal.ZERO),
                porMetodo.getOrDefault(MetodoPago.PLIN, BigDecimal.ZERO),
                porMetodo.getOrDefault(MetodoPago.TARJETA, BigDecimal.ZERO),
                porDia, ordenar(ranking), semana, gastos, totalGastos);
    }

    /** Lo que se va sumando de un día. */
    private static class Acumulado {
        long cuentas;
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal efectivo = BigDecimal.ZERO;
        BigDecimal digital = BigDecimal.ZERO;
        BigDecimal gastos = BigDecimal.ZERO;
        final Map<String, Vendido> productos = new HashMap<>();
        final Map<String, Vendido> platos = new HashMap<>();
    }

    private static class Vendido {
        long cantidad;
        BigDecimal subtotal = BigDecimal.ZERO;
    }

    private static void sumar(Map<String, Vendido> mapa, String nombre, long cantidad, BigDecimal subtotal) {
        Vendido v = mapa.computeIfAbsent(nombre, k -> new Vendido());
        v.cantidad += cantidad;
        v.subtotal = v.subtotal.add(subtotal);
    }

    /** De más vendido a menos; si empatan, el que dejó más plata y luego por nombre. */
    private static List<ProductoVendidoDto> ordenar(Map<String, Vendido> mapa) {
        return mapa.entrySet().stream()
                .map(e -> new ProductoVendidoDto(e.getKey(), e.getValue().cantidad, e.getValue().subtotal))
                .sorted(Comparator.comparing(ProductoVendidoDto::getCantidadVendida).reversed()
                        .thenComparing(ProductoVendidoDto::getSubtotalGenerado, Comparator.reverseOrder())
                        .thenComparing(ProductoVendidoDto::getProductoNombre))
                .toList();
    }

    private static String nombreDia(DayOfWeek dia) {
        String n = dia.getDisplayName(TextStyle.FULL, PERU);
        return n.substring(0, 1).toUpperCase(PERU) + n.substring(1);
    }

    private static LocalDateTime inicio(LocalDate fecha) {
        return fecha.atStartOfDay();
    }

    private static LocalDateTime fin(LocalDate fecha) {
        return fecha.plusDays(1).atStartOfDay().minusNanos(1);
    }

    private static BigDecimal aBigDecimal(Object valor) {
        if (valor == null) return BigDecimal.ZERO;
        if (valor instanceof BigDecimal b) return b;
        return new BigDecimal(valor.toString());
    }
}
