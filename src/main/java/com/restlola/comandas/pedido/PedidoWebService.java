package com.restlola.comandas.pedido;

import com.restlola.comandas.catalogo.Acompanamiento;
import com.restlola.comandas.catalogo.AcompanamientoRepository;
import com.restlola.comandas.catalogo.Carne;
import com.restlola.comandas.catalogo.CarneRepository;
import com.restlola.comandas.catalogo.CatalogoService;
import com.restlola.comandas.catalogo.Presa;
import com.restlola.comandas.catalogo.PresaRepository;
import com.restlola.comandas.catalogo.Producto;
import com.restlola.comandas.catalogo.ProductoPresaRepository;
import com.restlola.comandas.catalogo.ProductoRepository;
import com.restlola.comandas.catalogo.TipoAcompanamiento;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Pedidos de la carta pública que entran directo al sistema.
 * 1. El cliente pide: se guarda "por confirmar" (todavía no va a cocina ni descuenta nada).
 * 2. El mozo lo ve en Mesas y lo ACEPTA: se crea el pedido para llevar, va a cocina y se descuenta.
 *    O lo RECHAZA con un motivo, que el cliente ve en su pantalla.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class PedidoWebService {

    public static final String MENU = "MENU";          // entrada + segundo
    public static final String SEGUNDO = "SEGUNDO";    // segundo solo
    public static final String CARTA = "CARTA";        // plato a la carta
    public static final String SUELTO = "SUELTO";      // bebida o adicional

    private static final int MAXIMO_PLATOS = 30;
    private static final int MAXIMO_POR_IP = 3;          // en 10 minutos
    private static final int MAXIMO_PENDIENTES = 30;
    private static final String LETRAS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final SecureRandom AZAR = new SecureRandom();

    private final PedidoWebRepository repo;
    private final PedidoService pedidoService;
    private final CatalogoService catalogoService;
    private final ProductoRepository productoRepository;
    private final PresaRepository presaRepository;
    private final ProductoPresaRepository productoPresaRepository;
    private final CarneRepository carneRepository;
    private final AcompanamientoRepository acompanamientoRepository;
    private final ApplicationEventPublisher eventos;

    /** Un plato pedido desde la carta pública (ids; null = no aplica). */
    public record Item(String tipo, int cantidad, Integer entradaId, Integer productoId,
                       Integer presaId, Integer presa2Id, Integer carneId, Integer carne2Id,
                       Integer menestraId, Integer guarnicionId) {

        String aTexto() {
            return String.join("|", tipo, String.valueOf(cantidad), t(entradaId), t(productoId), t(presaId), t(presa2Id),
                    t(carneId), t(carne2Id), t(menestraId), t(guarnicionId));
        }

        static Item deTexto(String linea) {
            String[] p = linea.split("\\|", -1);
            return new Item(p[0], Integer.parseInt(p[1]), n(p[2]), n(p[3]), n(p[4]), n(p[5]), n(p[6]), n(p[7]), n(p[8]), n(p[9]));
        }

        private static String t(Integer x) { return x == null ? "" : String.valueOf(x); }

        private static Integer n(String s) { return s == null || s.isBlank() ? null : Integer.valueOf(s.trim()); }
    }

    // =====================================================
    //  El cliente pide
    // =====================================================

    public PedidoWeb crear(String cliente, String telefono, String entrega, String direccion, String distrito,
                           String hora, String nota,
                           List<Item> items, String ip) {
        if (!catalogoService.cartaPublicaActiva()) {
            throw new IllegalArgumentException("Por ahora no estamos tomando pedidos por aquí.");
        }
        String nombre = limpio(cliente, 60);
        if (nombre == null) throw new IllegalArgumentException("Escribe tu nombre.");
        String tel = telefono == null ? "" : telefono.replaceAll("[^0-9]", "");
        if (tel.length() == 11 && tel.startsWith("51")) tel = tel.substring(2);
        if (tel.length() < 9 || tel.length() > 15) throw new IllegalArgumentException("Escribe tu número de celular (9 dígitos).");
        boolean delivery = "DELIVERY".equalsIgnoreCase(entrega);
        String dir = limpio(direccion, 150);
        if (delivery && dir == null) throw new IllegalArgumentException("Escribe la dirección para el delivery.");
        String dist = limpio(distrito, 60);
        if (delivery && dist == null) throw new IllegalArgumentException("Escribe tu distrito para el delivery.");
        if (items == null || items.isEmpty()) throw new IllegalArgumentException("Tu pedido está vacío.");
        int platos = items.stream().mapToInt(Item::cantidad).sum();
        if (platos > MAXIMO_PLATOS) throw new IllegalArgumentException("Máximo " + MAXIMO_PLATOS + " platos por pedido. Para más, escríbenos.");
        if (ip != null && repo.countByIpAndCreadoEnAfter(ip, LocalDateTime.now().minusMinutes(10)) >= MAXIMO_POR_IP) {
            throw new IllegalArgumentException("Ya enviaste varios pedidos. Espera unos minutos o escríbenos por WhatsApp.");
        }
        if (repo.countByEstado(PedidoWeb.PENDIENTE) >= MAXIMO_PENDIENTES) {
            throw new IllegalArgumentException("Tenemos muchos pedidos por confirmar. Intenta en unos minutos.");
        }

        // Se arma y se cobra aquí (no se confía en el precio que manda el navegador)
        StringBuilder detalle = new StringBuilder(), resumen = new StringBuilder();
        BigDecimal total = BigDecimal.ZERO;
        for (Item it : items) {
            Armado a = armar(it);
            detalle.append(it.aTexto()).append('\n');
            resumen.append(it.cantidad()).append("× ").append(a.texto()).append('\n');
            total = total.add(a.precio().multiply(BigDecimal.valueOf(it.cantidad())));
        }
        BigDecimal costoDelivery = delivery ? catalogoService.precioMenu(CatalogoService.PRECIO_DELIVERY) : BigDecimal.ZERO;

        PedidoWeb w = new PedidoWeb();
        w.setCodigo(codigoNuevo());
        w.setCliente(nombre);
        w.setTelefono(tel);
        w.setEntrega(delivery ? "DELIVERY" : "RECOJO");
        w.setDireccion(delivery ? dir : null);
        w.setDistrito(delivery ? dist : null);
        w.setHora(limpio(hora, 30));
        w.setNota(limpio(nota, 150));
        w.setDetalle(detalle.toString());
        w.setResumen(resumen.toString());
        w.setDelivery(costoDelivery);
        w.setTotal(total.add(costoDelivery));
        w.setIp(ip == null ? null : ip.substring(0, Math.min(ip.length(), 45)));
        repo.save(w);
        eventos.publishEvent(new CambioPedidoEvent(0, false));   // Mesas se actualiza y suena
        return w;
    }

    private record Armado(String texto, BigDecimal precio) { }

    /** Revisa que el plato se pueda pedir hoy y calcula cómo sale y cuánto cuesta (para llevar). */
    private Armado armar(Item it) {
        if (it.cantidad() < 1 || it.cantidad() > 20) throw new IllegalArgumentException("Cantidad no válida.");
        String tipo = it.tipo() == null ? "" : it.tipo();
        Producto plato = disponible(it.productoId());
        String cat = plato.getCategoria().getCodigo();
        switch (tipo) {
            case MENU, SEGUNDO -> { if (!"SEGUNDO".equals(cat)) throw noValido(); }
            case CARTA -> { if (!"CARTA".equals(cat)) throw noValido(); }
            case SUELTO -> {
                if (!("BEBIDA".equals(cat) || "ADICIONAL".equals(cat)) || plato.getLlevaPresa() || plato.getLlevaCarne()) throw noValido();
            }
            default -> throw noValido();
        }
        Producto entrada = null;
        if (MENU.equals(tipo)) {
            entrada = disponible(it.entradaId());
            if (!"ENTRADA".equals(entrada.getCategoria().getCodigo())) throw noValido();
        }
        PedidoDetalle d = new PedidoDetalle();   // solo para escribir el plato igual que en la comanda
        d.setProducto(plato);
        d.setEntrada(entrada);
        if (plato.getLlevaPresa()) {
            d.setPresa(presa(plato, it.presaId(), true));
            d.setPresa2(presa(plato, it.presa2Id(), false));
        }
        if (plato.getLlevaCarne()) d.setCarne(carne(it.carneId(), true));
        if (plato.getLlevaCarne() || plato.isCarneAdicional()) d.setCarne2(carne(it.carne2Id(), false));
        if ("SEGUNDO".equals(cat) && Boolean.TRUE.equals(plato.getLlevaAcompanamiento())) {
            d.setMenestra(acomp(it.menestraId(), TipoAcompanamiento.MENESTRA));
            d.setGuarnicion(acomp(it.guarnicionId(), TipoAcompanamiento.GUARNICION));
        }
        BigDecimal extra = catalogoService.precioMenu(CatalogoService.PRECIO_PRESA_EXTRA)
                .multiply(BigDecimal.valueOf(d.getDobles()));
        BigDecimal precio = switch (tipo) {
            case MENU -> catalogoService.precioMenu(CatalogoService.PRECIO_MENU_LLEVAR)
                    .add(entrada.getRecargoMenu()).add(plato.getRecargoMenu()).add(extra);
            case SUELTO -> plato.getPrecio();
            default -> plato.getPrecio().add(extra);
        };
        String texto = PedidoService.textoCorto(d) + (SEGUNDO.equals(tipo) ? " (solo)" : "");
        return new Armado(texto, precio);
    }

    private Producto disponible(Integer id) {
        if (id == null) throw noValido();
        Producto p = productoRepository.findById(id).orElseThrow(this::noValido);
        if (!Boolean.TRUE.equals(p.getActivo()) || !Boolean.TRUE.equals(p.getDisponible()) || p.isAgotado()) {
            throw new IllegalArgumentException("Ya no hay " + p.getNombre() + " hoy. Quítalo de tu pedido.");
        }
        if (!Boolean.TRUE.equals(p.getEnCartaPublica())) {
            throw new IllegalArgumentException(p.getNombre() + " es solo para el local. Quítalo de tu pedido.");
        }
        return p;
    }

    private Presa presa(Producto plato, Integer id, boolean obligatoria) {
        if (id == null) {
            if (obligatoria) throw new IllegalArgumentException("Elige la presa de " + plato.getNombre() + ".");
            return null;
        }
        Presa presa = presaRepository.findById(id).orElseThrow(this::noValido);
        Integer quedan = productoPresaRepository.stockActual(plato.getId(), id);
        if (!Boolean.TRUE.equals(presa.getActivo()) || (quedan != null && quedan <= 0)) {
            throw new IllegalArgumentException("Ya no hay " + presa.getNombre().toLowerCase() + " para " + plato.getNombre() + ".");
        }
        return presa;
    }

    private Carne carne(Integer id, boolean obligatoria) {
        if (id == null) {
            if (obligatoria) throw new IllegalArgumentException("Elige la carne.");
            return null;
        }
        Carne c = carneRepository.findById(id).orElseThrow(this::noValido);
        if (!Boolean.TRUE.equals(c.getActivo()) || !Boolean.TRUE.equals(c.getDisponible())) {
            throw new IllegalArgumentException("Hoy no hay " + c.getNombre().toLowerCase() + ".");
        }
        if (c.isAgotado()) {
            throw new IllegalArgumentException("Ya no hay " + c.getNombre().toLowerCase() + ". Elige otra carne.");
        }
        return c;
    }

    private Acompanamiento acomp(Integer id, TipoAcompanamiento tipo) {
        if (id == null) return null;
        Acompanamiento a = acompanamientoRepository.findById(id).orElseThrow(this::noValido);
        if (a.getTipo() != tipo || !Boolean.TRUE.equals(a.getActivo()) || !Boolean.TRUE.equals(a.getDisponible())) {
            throw new IllegalArgumentException("Hoy no hay " + a.getNombre().toLowerCase() + ".");
        }
        return a;
    }

    private IllegalArgumentException noValido() {
        return new IllegalArgumentException("Algo de tu pedido ya no está en la carta. Recarga la página.");
    }

    private String codigoNuevo() {
        for (int intento = 0; intento < 20; intento++) {
            StringBuilder c = new StringBuilder();
            for (int i = 0; i < 6; i++) c.append(LETRAS.charAt(AZAR.nextInt(LETRAS.length())));
            if (!repo.existsByCodigo(c.toString())) return c.toString();
        }
        throw new IllegalStateException("No se pudo crear el código del pedido.");
    }

    private static String limpio(String texto, int max) {
        if (texto == null) return null;
        String t = texto.trim().replaceAll("\\s+", " ");
        if (t.isEmpty()) return null;
        return t.length() > max ? t.substring(0, max) : t;
    }

    // =====================================================
    //  El mozo lo atiende
    // =====================================================

    @Transactional(readOnly = true)
    public List<PedidoWeb> pendientes() {
        return repo.findByEstadoOrderByIdAsc(PedidoWeb.PENDIENTE);
    }

    @Transactional(readOnly = true)
    public long cuantosPendientes() {
        return repo.countByEstado(PedidoWeb.PENDIENTE);
    }

    /**
     * Acepta el pedido: se crea el pedido para llevar con todos sus platos, va a cocina y se descuenta.
     * Si algo ya no alcanza, no se crea nada y el pedido web sigue por confirmar.
     */
    public Pedido aceptar(Integer id, String usuario) {
        PedidoWeb w = repo.findById(id).orElseThrow(() -> new IllegalArgumentException("Ese pedido web no existe."));
        if (!PedidoWeb.PENDIENTE.equals(w.getEstado())) {
            throw new IllegalArgumentException("Ese pedido web ya fue atendido.");
        }
        // Menús primero (cada entrada con su segundo), después los segundos solos: así se emparejan bien
        List<Integer> entradas = new ArrayList<>(), segundos = new ArrayList<>(), carta = new ArrayList<>(), sueltos = new ArrayList<>();
        List<PedidoService.Eleccion> elecciones = new ArrayList<>(), eleccionesCarta = new ArrayList<>();
        List<Item> items = w.getDetalle().lines().filter(l -> !l.isBlank()).map(Item::deTexto).toList();
        for (String tipo : List.of(MENU, SEGUNDO, CARTA, SUELTO)) {
            for (Item it : items) {
                if (!tipo.equals(it.tipo())) continue;
                PedidoService.Eleccion el = new PedidoService.Eleccion(it.presaId(), it.presa2Id(), it.carneId(), it.carne2Id(),
                        it.menestraId(), it.guarnicionId());
                for (int i = 0; i < it.cantidad(); i++) {
                    switch (tipo) {
                        case MENU -> { entradas.add(it.entradaId()); segundos.add(it.productoId()); elecciones.add(el); }
                        case SEGUNDO -> { segundos.add(it.productoId()); elecciones.add(el); }
                        case CARTA -> { carta.add(it.productoId()); eleccionesCarta.add(el); }
                        default -> sueltos.add(it.productoId());
                    }
                }
            }
        }
        Pedido p = pedidoService.abrirParaLlevar(w.getCliente(), usuario);
        if (!entradas.isEmpty() || !segundos.isEmpty() || !carta.isEmpty()) {
            pedidoService.agregarMenus(p.getId(), entradas, segundos, elecciones, carta, eleccionesCarta,
                    null, null, null, null, null, true, "TODO", null);
        }
        if (!sueltos.isEmpty()) {
            pedidoService.agregarSueltos(p.getId(), sueltos, null, null, null, null, null, true, null);
        }
        if (w.getDelivery() != null && w.getDelivery().signum() > 0) {
            pedidoService.cambiarDelivery(p.getId(), w.getDelivery());
        }
        StringBuilder obs = new StringBuilder("Pedido web ").append(w.getCodigo())
                .append(" · Cel. ").append(w.getTelefonoBonito())
                .append(w.isEsDelivery() ? " · Delivery: " + w.getDireccionCompleta() : " · Recoge en el local");
        if (w.getHora() != null) obs.append(" · Hora: ").append(w.getHora());
        if (w.getNota() != null) obs.append(" · Nota: ").append(w.getNota());
        pedidoService.anotar(p.getId(), obs.toString());

        w.setEstado(PedidoWeb.ACEPTADO);
        w.setPedidoId(p.getId());
        w.setAtendidoEn(LocalDateTime.now());
        w.setAtendidoPor(usuario);
        return p;
    }

    public void rechazar(Integer id, String motivo, String usuario) {
        PedidoWeb w = repo.findById(id).orElseThrow(() -> new IllegalArgumentException("Ese pedido web no existe."));
        if (!PedidoWeb.PENDIENTE.equals(w.getEstado())) {
            throw new IllegalArgumentException("Ese pedido web ya fue atendido.");
        }
        w.setEstado(PedidoWeb.RECHAZADO);
        w.setMotivo(limpio(motivo, 150));
        w.setAtendidoEn(LocalDateTime.now());
        w.setAtendidoPor(usuario);
        eventos.publishEvent(new CambioPedidoEvent(0, false));
    }

    /** Para que el cliente vea cómo va su pedido (con el código que le dimos). */
    @Transactional(readOnly = true)
    public PedidoWeb porCodigo(String codigo) {
        String c = codigo == null ? "" : codigo.trim().toUpperCase();
        return repo.findByCodigo(c).orElse(null);
    }
}
