package com.restlola.comandas.pago;

import com.restlola.comandas.pedido.EstadoPedido;
import com.restlola.comandas.pedido.Pedido;
import com.restlola.comandas.pedido.PedidoRepository;
import com.restlola.comandas.pedido.PedidoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class CajaService {

    private final PedidoRepository pedidoRepository;
    private final PagoRepository pagoRepository;
    private final PedidoService pedidoService;

    @Transactional(readOnly = true)
    public List<CuentaCaja> cuentasAbiertas() {
        java.util.Set<Integer> conLineas = pedidoService.idsConLineas();   // los pedidos vacíos no se cobran
        return pedidoRepository.findConMesaPorEstado(EstadoPedido.ABIERTO).stream()
                .filter(p -> conLineas.contains(p.getId()))
                .map(this::armarCuenta)
                .toList();
    }

    @Transactional(readOnly = true)
    public CuentaCaja cuenta(Integer pedidoId) {
        return armarCuenta(pedidoService.pedido(pedidoId));
    }

    @Transactional(readOnly = true)
    public List<Pago> pagos(Integer pedidoId) {
        return pagoRepository.findByPedidoId(pedidoId);
    }

    @Transactional(readOnly = true)
    public List<Pedido> cerradosHoy() {
        LocalDate hoy = LocalDate.now();
        return pedidoRepository.findCerradosEntre(EstadoPedido.PAGADO,
                hoy.atStartOfDay(), hoy.plusDays(1).atStartOfDay().minusNanos(1));
    }

    /**
     * Registra un pago. Si el efectivo recibido es mayor a lo que falta,
     * guarda solo lo que faltaba y devuelve el vuelto. Si la cuenta queda
     * completa, cierra el pedido y libera la mesa.
     */
    public Resultado registrarPago(Integer pedidoId, BigDecimal monto, MetodoPago metodo) {
        Pedido p = pedidoService.pedido(pedidoId);
        if (p.getEstado() != EstadoPedido.ABIERTO) {
            throw new IllegalArgumentException("El pedido ya está cerrado.");
        }
        if (metodo == null) {
            metodo = MetodoPago.EFECTIVO;   // un solo pago para todo
        }
        if (monto == null || monto.signum() <= 0) {
            throw new IllegalArgumentException("El monto debe ser mayor a cero.");
        }
        monto = monto.setScale(2, RoundingMode.HALF_UP);

        BigDecimal total = pedidoService.recalcularTotal(p);
        if (total.signum() <= 0) {
            throw new IllegalArgumentException("El pedido no tiene nada que cobrar.");
        }
        BigDecimal saldo = total.subtract(pagoRepository.sumarPagado(pedidoId));
        if (saldo.signum() <= 0) {
            pedidoService.marcarPagado(p);
            return new Resultado(BigDecimal.ZERO, true);
        }

        BigDecimal vuelto = BigDecimal.ZERO;
        if (monto.compareTo(saldo) > 0) {
            if (metodo != MetodoPago.EFECTIVO) {
                throw new IllegalArgumentException("Con " + metodo + " no puedes cobrar más de lo que falta (S/ " + saldo + ").");
            }
            vuelto = monto.subtract(saldo);
            monto = saldo;
        }

        Pago pago = new Pago();
        pago.setPedido(p);
        pago.setMonto(monto);
        pago.setMetodo(metodo);
        pagoRepository.save(pago);

        boolean completo = monto.compareTo(saldo) >= 0;
        if (completo) {
            pedidoService.marcarPagado(p);
        }
        return new Resultado(vuelto, completo);
    }

    /**
     * Cobra todo lo que falta de una vez (al deslizar la mesa en "Mesas").
     * Devuelve lo cobrado. La cuenta queda pagada y la mesa libre.
     */
    public BigDecimal cobrarTodo(Integer pedidoId) {
        Pedido p = pedidoService.pedido(pedidoId);
        if (p.getEstado() != EstadoPedido.ABIERTO) {
            throw new IllegalArgumentException("Esa cuenta ya estaba cerrada.");
        }
        BigDecimal total = pedidoService.recalcularTotal(p);
        if (total.signum() <= 0) {
            throw new IllegalArgumentException("Esa mesa no tiene nada que cobrar.");
        }
        BigDecimal saldo = total.subtract(pagoRepository.sumarPagado(pedidoId)).max(BigDecimal.ZERO);
        if (saldo.signum() > 0) {
            registrarPago(pedidoId, saldo, MetodoPago.EFECTIVO);
        } else {
            pedidoService.marcarPagado(p);
        }
        return saldo.setScale(2, RoundingMode.HALF_UP);
    }

    /** Lo ya pagado de cada pedido abierto, para mostrar en Mesas cuánto falta. */
    @Transactional(readOnly = true)
    public java.util.Map<Integer, BigDecimal> pagadoAbiertos() {
        java.util.Map<Integer, BigDecimal> m = new java.util.HashMap<>();
        for (Object[] fila : pagoRepository.pagadoPorPedido(EstadoPedido.ABIERTO)) {
            m.put((Integer) fila[0], (BigDecimal) fila[1]);
        }
        return m;
    }

    public void anular(Integer pedidoId) {
        pedidoService.anularPedido(pedidoId, pagoRepository.existsByPedidoId(pedidoId));
    }

    private CuentaCaja armarCuenta(Pedido p) {
        BigDecimal total = p.getTotal() == null ? BigDecimal.ZERO : p.getTotal();
        BigDecimal pagado = pagoRepository.sumarPagado(p.getId());
        return new CuentaCaja(p, PedidoService.etiqueta(p), total, pagado, total.subtract(pagado).max(BigDecimal.ZERO));
    }

    /** Resultado de un cobro: vuelto a entregar y si la cuenta quedó cerrada. */
    public record Resultado(BigDecimal vuelto, boolean cuentaCerrada) {
    }
}
