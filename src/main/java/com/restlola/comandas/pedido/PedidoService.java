package com.restlola.comandas.pedido;

import com.restlola.comandas.catalogo.Acompanamiento;
import com.restlola.comandas.catalogo.AcompanamientoRepository;
import com.restlola.comandas.catalogo.Carne;
import com.restlola.comandas.catalogo.CatalogoService;
import com.restlola.comandas.catalogo.Presa;
import com.restlola.comandas.catalogo.PresaRepository;
import com.restlola.comandas.catalogo.Producto;
import com.restlola.comandas.catalogo.ProductoPresaRepository;
import com.restlola.comandas.catalogo.ProductoRepository;
import com.restlola.comandas.catalogo.SeccionCarta;
import com.restlola.comandas.catalogo.TipoAcompanamiento;
import com.restlola.comandas.mesa.EstadoMesa;
import com.restlola.comandas.mesa.Mesa;
import com.restlola.comandas.mesa.MesaRepository;
import com.restlola.comandas.pago.Pago;
import com.restlola.comandas.pago.PagoRepository;
import com.restlola.comandas.usuario.Usuario;
import com.restlola.comandas.usuario.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class PedidoService {

    /** Orden en que se muestran las zonas en el mapa de mesas. */
    private static final List<String> ORDEN_ZONAS = List.of("M", "A", "B");

    private static final int CANTIDAD_MAXIMA = 20;

    /** Entradas (o segundos) que se pueden contar de una vez al armar menús. */
    private static final int MAXIMO_POR_VEZ = 40;

    /** Extras gratis para llevar, en el orden en que se muestran. */
    public static final List<String> EXTRAS_LLEVAR = List.of("Cubiertos", "Ají", "Mayonesa", "Refresco", "Limón");

    private final PedidoRepository pedidoRepository;
    private final PedidoDetalleRepository detalleRepository;
    private final MesaRepository mesaRepository;
    private final ProductoRepository productoRepository;
    private final PresaRepository presaRepository;
    private final ProductoPresaRepository productoPresaRepository;
    private final AcompanamientoRepository acompanamientoRepository;
    private final UsuarioRepository usuarioRepository;
    private final PagoRepository pagoRepository;
    private final CatalogoService catalogoService;
    private final ApplicationEventPublisher eventos;

    // =====================================================
    //  Consultas
    // =====================================================

    /** Mapa de mesas agrupado por zona, con el pedido abierto de cada mesa ocupada. */
    @Transactional(readOnly = true)
    public List<ZonaMesas> mapaMesas() {
        Set<Integer> conLineas = idsConLineas();
        Map<Integer, Pedido> abiertosPorMesa = pedidoRepository.findConMesaPorEstado(EstadoPedido.ABIERTO).stream()
                .filter(p -> p.getMesa() != null && conLineas.contains(p.getId()))
                .collect(Collectors.toMap(p -> p.getMesa().getId(), Function.identity(), (a, b) -> a));

        Map<String, List<MesaVista>> porZona = new LinkedHashMap<>();
        mesaRepository.findAll().stream()
                .filter(Mesa::getActivo)
                .sorted(Comparator.comparing((Mesa m) -> ordenZona(m.getZona())).thenComparing(Mesa::getNumero))
                .forEach(m -> {
                    Pedido p = abiertosPorMesa.get(m.getId());
                    MesaVista vista = new MesaVista(m, p != null ? p.getId() : null, p != null ? p.getTotal() : null);
                    porZona.computeIfAbsent(m.getZona(), z -> new ArrayList<>()).add(vista);
                });

        List<ZonaMesas> zonas = new ArrayList<>();
        porZona.forEach((zona, mesas) -> zonas.add(new ZonaMesas(zona, mesas)));
        return zonas;
    }

    /** Una línea de lo pedido, corta, para la tarjeta de la mesa: "2× Sopa + Milanesa con papas fritas". */
    @lombok.Getter
    @lombok.AllArgsConstructor
    public static class ItemResumen {
        private final int cantidad;
        private final String texto;
        /** PENDIENTE, EN_PREPARACION, LISTO o ENTREGADO */
        private final String estado;
    }

    /** Lo que lleva pedido cada pedido abierto (por id), en el orden en que sale. */
    @Transactional(readOnly = true)
    public Map<Integer, List<ItemResumen>> resumenAbiertos() {
        List<PedidoDetalle> lineas = new ArrayList<>(
                detalleRepository.findAbiertasActivas(EstadoPedido.ABIERTO, EstadoDetalle.ANULADO));
        lineas.sort(Comparator.comparingInt(PedidoService::ordenSalida).thenComparing(PedidoDetalle::getId));
        Map<Integer, List<ItemResumen>> resumen = new LinkedHashMap<>();
        for (PedidoDetalle d : lineas) {
            resumen.computeIfAbsent(d.getPedido().getId(), k -> new ArrayList<>())
                    .add(new ItemResumen(d.getCantidad(), textoCorto(d), d.getEstado().name()));
        }
        return resumen;
    }

    /** "Sopa de la casa + Milanesa con papas fritas + milanesa adicional" (igual que en la comanda). */
    static String textoCorto(PedidoDetalle d) {
        StringBuilder t = new StringBuilder();
        if (d.getEntrada() != null) t.append(d.getEntrada().getNombreConUnidades()).append(" + ");
        t.append(d.getProducto().getNombreConUnidades());
        if (d.getPresaTexto() != null) t.append(' ').append(d.getPresaTexto());
        if (d.getAcompanamiento() != null) t.append(' ').append(d.getAcompanamiento());
        if (d.getAdicionalTexto() != null) t.append(' ').append(d.getAdicionalTexto());
        return t.toString();
    }

    @Transactional(readOnly = true)
    public List<Pedido> paraLlevarAbiertos() {
        Set<Integer> conLineas = idsConLineas();
        return pedidoRepository.findConMesaPorEstado(EstadoPedido.ABIERTO).stream()
                .filter(p -> p.getTipo() == TipoPedido.LLEVAR && conLineas.contains(p.getId()))
                .toList();
    }

    /** Los días que tienen pedidos para llevar sin cobrar, del más reciente al más antiguo, con cuántos hay. */
    public static List<DiaLlevar> diasDe(List<Pedido> paraLlevar) {
        Map<String, Integer> porDia = new java.util.TreeMap<>(Comparator.reverseOrder());
        for (Pedido p : paraLlevar) {
            porDia.merge(p.getDiaCreado(), 1, Integer::sum);
        }
        String hoy = java.time.LocalDate.now().toString();
        return porDia.entrySet().stream()
                .map(e -> new DiaLlevar(e.getKey(), FechaCorta.dia(java.time.LocalDate.parse(e.getKey())),
                        e.getValue(), e.getKey().equals(hoy)))
                .toList();
    }

    /** Ids de los pedidos abiertos que ya tienen algo pedido. Un pedido sin nada es solo un borrador. */
    @Transactional(readOnly = true)
    public Set<Integer> idsConLineas() {
        return new java.util.HashSet<>(detalleRepository.idsConLineas(EstadoPedido.ABIERTO, EstadoDetalle.ANULADO));
    }

    // =====================================================
    //  Pedidos vacíos (entraron a la mesa y salieron sin pedir)
    // =====================================================

    /**
     * Al salir de la mesa:
     *  - si no se pidió nada (ni se pagó), el pedido se borra;
     *  - si se pidió pero se anuló TODO (y no hay pagos), se cierra como ANULADO (queda en el historial).
     * En los dos casos la mesa queda libre.
     */
    public boolean descartarSiVacio(Integer pedidoId) {
        Pedido p = pedidoRepository.findCompleto(pedidoId).orElse(null);
        if (p == null || p.getEstado() != EstadoPedido.ABIERTO) return false;
        if (pagoRepository.existsByPedidoId(pedidoId)) return false;
        if (detalleRepository.contarDelPedido(pedidoId) == 0) {
            borrarVacio(p);
            return true;
        }
        if (detalleRepository.contarActivasDelPedido(pedidoId, EstadoDetalle.ANULADO) == 0) {
            cerrarTodoAnulado(p);
            return true;
        }
        return false;
    }

    /** Cada 10 minutos limpia lo que quedó de hace más de 30 minutos (por si salieron con "atrás"). */
    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 600_000, initialDelay = 60_000)
    public void limpiarPedidosVacios() {
        LocalDateTime antes = LocalDateTime.now().minusMinutes(30);
        for (Pedido p : pedidoRepository.findVaciosAntesDe(EstadoPedido.ABIERTO, antes)) {
            borrarVacio(p);
        }
        for (Pedido p : pedidoRepository.findTodoAnuladoAntesDe(EstadoPedido.ABIERTO, EstadoDetalle.ANULADO, antes)) {
            cerrarTodoAnulado(p);
        }
    }

    private void borrarVacio(Pedido p) {
        liberarSiNoHayOtro(p);
        Integer id = p.getId();
        pedidoRepository.delete(p);
        publicar(id, false);
    }

    /** Se anularon todos los platos y no hay pagos: el pedido se cierra como anulado y la mesa queda libre. */
    private void cerrarTodoAnulado(Pedido p) {
        p.setEstado(EstadoPedido.ANULADO);
        p.setCerradoEn(LocalDateTime.now());
        p.setTotal(BigDecimal.ZERO);
        liberarSiNoHayOtro(p);
        publicar(p, false);
    }

    /** Libera la mesa, salvo que tenga otro pedido abierto. */
    private void liberarSiNoHayOtro(Pedido p) {
        if (p.getMesa() != null && pedidoRepository.findConMesaPorEstado(EstadoPedido.ABIERTO).stream()
                .noneMatch(o -> !o.getId().equals(p.getId()) && o.getMesa() != null && o.getMesa().getId().equals(p.getMesa().getId()))) {
            p.getMesa().setEstado(EstadoMesa.LIBRE);
        }
    }

    @Transactional(readOnly = true)
    public Pedido pedido(Integer id) {
        return pedidoRepository.findCompleto(id)
                .orElseThrow(() -> new IllegalArgumentException("El pedido no existe."));
    }

    /** Líneas del pedido en el orden en que salen: entradas, menús, segundos y platos, adicionales y bebidas. */
    @Transactional(readOnly = true)
    public List<PedidoDetalle> lineas(Integer pedidoId) {
        List<PedidoDetalle> lineas = new ArrayList<>(detalleRepository.findDelPedido(pedidoId));
        lineas.sort(Comparator.comparingInt(PedidoService::ordenSalida).thenComparing(PedidoDetalle::getId));
        return lineas;
    }

    private static int ordenSalida(PedidoDetalle d) {
        if (d.getTipoLinea() == TipoLinea.MENU) return 1;
        return switch (d.getProducto().getCategoria().getCodigo()) {
            case "ENTRADA" -> 0;
            case "SEGUNDO", "CARTA" -> 2;
            case "BEBIDA" -> 4;
            default -> 3;
        };
    }

    /** Lo que el mozo puede elegir hoy (solo lo marcado como disponible). */
    @Transactional(readOnly = true)
    public OpcionesPedido opciones(TipoPedido tipo) {
        List<Producto> entradas = new ArrayList<>();
        List<Producto> segundos = new ArrayList<>();
        List<SeccionCarta> sueltos = new ArrayList<>();

        for (SeccionCarta s : catalogoService.seccionesCarta()) {
            List<Producto> disponibles = s.getProductos().stream().filter(Producto::getDisponible).toList();
            if (disponibles.isEmpty()) continue;
            if ("ENTRADA".equals(s.getCodigo())) entradas.addAll(disponibles);
            if ("SEGUNDO".equals(s.getCodigo())) segundos.addAll(disponibles);
            sueltos.add(new SeccionCarta(s.getCodigo(), s.getNombre(), disponibles));
        }

        return new OpcionesPedido(
                entradas,
                segundos,
                sueltos,
                presaRepository.findByActivoTrueOrderByIdAsc(),
                catalogoService.presasJson(),
                catalogoService.carnesDisponibles(),
                acompanamientosDisponibles(TipoAcompanamiento.MENESTRA),
                acompanamientosDisponibles(TipoAcompanamiento.GUARNICION),
                precioMenu(tipo),
                precioMenu(TipoPedido.LLEVAR),
                precioMenu(TipoPedido.SALON),
                precioExtraDoble(),
                EXTRAS_LLEVAR);
    }

    /** Pedidos agrupados para la pantalla de cocina. */
    @Transactional(readOnly = true)
    public List<TicketCocina> ticketsCocina() {
        List<PedidoDetalle> lineas = detalleRepository.findParaCocina(
                EstadoPedido.ANULADO, List.of(EstadoDetalle.PENDIENTE, EstadoDetalle.EN_PREPARACION));

        Map<Integer, List<PedidoDetalle>> porPedido = new LinkedHashMap<>();
        for (PedidoDetalle d : lineas) {
            porPedido.computeIfAbsent(d.getPedido().getId(), k -> new ArrayList<>()).add(d);
        }

        LocalDateTime ahora = LocalDateTime.now();
        List<TicketCocina> tickets = new ArrayList<>();
        for (List<PedidoDetalle> grupo : porPedido.values()) {
            Pedido p = grupo.get(0).getPedido();
            LocalDateTime masAntigua = grupo.stream()
                    .map(PedidoDetalle::getCreadoEn)
                    .filter(f -> f != null)
                    .min(Comparator.naturalOrder())
                    .orElse(ahora);
            long segundos = Math.max(0, Duration.between(masAntigua, ahora).getSeconds());
            tickets.add(new TicketCocina(p.getId(), etiqueta(p), p.getTipo() == TipoPedido.LLEVAR, segundos, grupo));
        }
        return tickets;
    }

    // =====================================================
    //  Abrir pedidos
    // =====================================================

    /** Abre la mesa. Si ya tiene un pedido abierto, devuelve ese. */
    public Pedido abrirMesa(Integer mesaId, String username) {
        Mesa mesa = mesaRepository.findById(mesaId)
                .orElseThrow(() -> new IllegalArgumentException("La mesa no existe."));

        var existente = pedidoRepository.findFirstByMesaIdAndEstado(mesaId, EstadoPedido.ABIERTO);
        if (existente.isPresent()) {
            Pedido e = existente.get();
            boolean todoAnulado = detalleRepository.contarDelPedido(e.getId()) > 0
                    && detalleRepository.contarActivasDelPedido(e.getId(), EstadoDetalle.ANULADO) == 0
                    && !pagoRepository.existsByPedidoId(e.getId());
            if (!todoAnulado) {
                return e;
            }
            // Quedó un pedido con todo anulado: se cierra y se empieza una comanda limpia
            cerrarTodoAnulado(e);
        }

        Pedido p = nuevoPedido(TipoPedido.SALON, username);
        p.setMesa(mesa);
        // La mesa recién queda ocupada cuando piden algo (si salen sin pedir, sigue libre)
        pedidoRepository.save(p);
        publicar(p, false);
        return p;
    }

    /** Nombre del cliente de un pedido para llevar (obligatorio). */
    public void cambiarCliente(Integer pedidoId, String cliente) {
        Pedido p = pedidoAbierto(pedidoId);
        if (p.getTipo() != TipoPedido.LLEVAR) {
            throw new IllegalArgumentException("Solo los pedidos para llevar llevan nombre de cliente.");
        }
        p.setCliente(nombreCliente(cliente));
        publicar(p, false);
    }

    /** Todo pedido para llevar va a nombre de alguien, para saber de quién es al entregarlo. */
    public Pedido abrirParaLlevar(String cliente, String username) {
        String nombre = nombreCliente(cliente);
        Pedido p = nuevoPedido(TipoPedido.LLEVAR, username);
        p.setCliente(nombre);
        pedidoRepository.save(p);
        publicar(p, false);
        return p;
    }

    private String nombreCliente(String cliente) {
        String nombre = cliente == null ? "" : cliente.trim().replaceAll("\\s+", " ");
        if (nombre.isEmpty()) {
            throw new IllegalArgumentException("Escribe a nombre de quién es el pedido para llevar.");
        }
        return recortar(nombre, 80);
    }

    // =====================================================
    //  Agregar líneas
    // =====================================================

    /**
     * Lo que se eligió para UN plato: su presa y su carne, y si es doble, la segunda.
     * Así en una mesa de cuatro, cada tallarín puede ir con su carne (filete, milanesa, chuleta...).
     */
    public record Eleccion(Integer presaId, Integer presa2Id, Integer carneId, Integer carne2Id,
                           Integer menestraId, Integer guarnicionId) {
        public static final Eleccion NINGUNA = new Eleccion(null, null, null, null, null, null);

        /** Sin acompañamiento propio (se usa el general, si lo hay). */
        public Eleccion(Integer presaId, Integer presa2Id, Integer carneId, Integer carne2Id) {
            this(presaId, presa2Id, carneId, carne2Id, null, null);
        }

        /** Menestra de este plato; si no eligió, la general (páginas viejas). */
        Integer menestraO(Integer general) { return menestraId != null ? menestraId : general; }

        Integer guarnicionO(Integer general) { return guarnicionId != null ? guarnicionId : general; }
    }

    /**
     * Arma varios menús de una vez (el mozo cuenta en las tarjetas: 2 sopas, 1 ensalada; 2 secos, 1 tallarín).
     * Las entradas y los segundos se emparejan en el orden en que el mozo los tocó:
     * la 1.ª entrada va con el 1.º segundo, la 2.ª con el 2.º, etc. Cada pareja es un menú.
     * Lo que sobra (más entradas que segundos o al revés) primero completa lo pedido suelto antes
     * (la sopa sola de hace rato + el segundo de ahora = un menú); si no hay con qué, va como plato suelto:
     * así también se puede pedir solo la entrada o solo el segundo.
     * Cada segundo trae su propia elección (presa, carne y si es doble), en el mismo orden.
     * Menestra y guarnición se aplican a todos los segundos de esta vez.
     * Platos iguales con lo mismo elegido se juntan en una línea con su cantidad.
     * Si algo no alcanza, no se guarda nada.
     */
    public void agregarMenus(Integer pedidoId, List<Integer> entradaIds, List<Integer> segundoIds,
                             List<Eleccion> elecciones, Integer menestraId, Integer guarnicionId, String nota,
                             boolean paraLlevar, String llevarParte, List<String> extras) {
        agregarMenus(pedidoId, entradaIds, segundoIds, elecciones, null, null, menestraId, guarnicionId, nota,
                paraLlevar, llevarParte, extras);
    }

    /**
     * Igual, y además platos a la carta (Lomo saltado, Arroz a la cubana...) en el mismo envío.
     * Cada plato a la carta trae su propia presa/carne/doble; va para llevar si el segundo va para llevar.
     */
    public void agregarMenus(Integer pedidoId, List<Integer> entradaIds, List<Integer> segundoIds,
                             List<Eleccion> elecciones, List<Integer> cartaIds, List<Eleccion> eleccionesCarta,
                             Integer menestraId, Integer guarnicionId, String nota,
                             boolean paraLlevar, String llevarParte, List<String> extras) {
        agregarMenus(pedidoId, entradaIds, segundoIds, elecciones, cartaIds, eleccionesCarta, menestraId, guarnicionId,
                nota, null, null, paraLlevar, llevarParte, extras);
    }

    /**
     * Con una nota por plato: "notas" va en el orden de los platos del menú (el 1.º menú, el 2.º...;
     * lo que sobra, entrada o segundo solo, sigue en el mismo orden) y "notasCarta" en el de los platos a la carta.
     * Dos platos iguales con distinta nota van en líneas separadas, así la cocina ve cuál es cuál.
     */
    public void agregarMenus(Integer pedidoId, List<Integer> entradaIds, List<Integer> segundoIds,
                             List<Eleccion> elecciones, List<Integer> cartaIds, List<Eleccion> eleccionesCarta,
                             Integer menestraId, Integer guarnicionId, String nota,
                             List<String> notas, List<String> notasCarta,
                             boolean paraLlevar, String llevarParte, List<String> extras) {
        Pedido p = pedidoAbierto(pedidoId);
        // Qué va para llevar: TODO, solo la ENTRADA o solo el SEGUNDO
        String parte = llevarParte == null ? "TODO" : llevarParte.trim().toUpperCase();
        boolean entradaLlevar = paraLlevar && !"SEGUNDO".equals(parte);
        boolean segundoLlevar = paraLlevar && !"ENTRADA".equals(parte);
        List<Integer> entradas = entradaIds == null ? List.of() : entradaIds.stream().filter(java.util.Objects::nonNull).toList();
        List<Integer> segundos = segundoIds == null ? List.of() : segundoIds.stream().filter(java.util.Objects::nonNull).toList();
        List<Integer> carta = cartaIds == null ? List.of() : cartaIds.stream().filter(java.util.Objects::nonNull).toList();
        if (entradas.isEmpty() && segundos.isEmpty() && carta.isEmpty()) {
            throw new IllegalArgumentException("Elige al menos una entrada, un segundo o un plato a la carta.");
        }
        if (entradas.size() > MAXIMO_POR_VEZ || segundos.size() > MAXIMO_POR_VEZ || carta.size() > MAXIMO_POR_VEZ) {
            throw new IllegalArgumentException("Máximo " + MAXIMO_POR_VEZ + " de cada uno por vez.");
        }
        java.util.function.IntFunction<Eleccion> eleccion = i ->
                elecciones != null && i < elecciones.size() && elecciones.get(i) != null ? elecciones.get(i) : Eleccion.NINGUNA;

        // Parejas iguales (misma entrada, mismo segundo y lo mismo elegido) se juntan: 2× Sopa + Seco (pierna)
        record Menu(Integer entrada, Integer segundo, Eleccion eleccion, String nota) { }
        record Solo(Integer segundo, Eleccion eleccion, String nota) { }
        Map<Menu, Integer> menus = new LinkedHashMap<>();
        int parejas = Math.min(entradas.size(), segundos.size());
        for (int i = 0; i < parejas; i++) {
            menus.merge(new Menu(entradas.get(i), segundos.get(i), eleccion.apply(i), notaDe(notas, i, nota)), 1, Integer::sum);
        }
        menus.forEach((m, cantidad) ->
                lineaMenu(p, m.entrada(), m.segundo(), m.eleccion(), menestraId, guarnicionId,
                        cantidad, m.nota(), entradaLlevar, segundoLlevar, extras));

        // Lo que sobra completa lo que ya se pidió suelto en este pedido: si antes pidió la sopa sola
        // y ahora pide el segundo (o al revés), es UN menú al precio del menú, no dos platos sueltos.
        int desdeSegundo = parejas;
        if (desdeSegundo < segundos.size()) {
            java.util.Deque<PedidoDetalle> sueltas = sueltosParaCompletar(p, "ENTRADA");
            while (desdeSegundo < segundos.size() && !sueltas.isEmpty()) {
                completarConSegundo(p, sueltas.poll(), segundos.get(desdeSegundo), eleccion.apply(desdeSegundo),
                        menestraId, guarnicionId, notaDe(notas, desdeSegundo, nota), segundoLlevar, extras);
                desdeSegundo++;
            }
        }
        int desdeEntrada = parejas;
        if (desdeEntrada < entradas.size()) {
            java.util.Deque<PedidoDetalle> sueltos = sueltosParaCompletar(p, "SEGUNDO");
            while (desdeEntrada < entradas.size() && !sueltos.isEmpty()) {
                completarConEntrada(p, sueltos.poll(), entradas.get(desdeEntrada),
                        notaDe(notas, desdeEntrada, nota), entradaLlevar, extras);
                desdeEntrada++;
            }
        }

        Map<Solo, Integer> entradasSolas = new LinkedHashMap<>();
        for (int i = desdeEntrada; i < entradas.size(); i++) {
            entradasSolas.merge(new Solo(entradas.get(i), Eleccion.NINGUNA, notaDe(notas, i, nota)), 1, Integer::sum);
        }
        Map<Solo, Integer> segundosSolos = new LinkedHashMap<>();
        for (int i = desdeSegundo; i < segundos.size(); i++) {
            segundosSolos.merge(new Solo(segundos.get(i), eleccion.apply(i), notaDe(notas, i, nota)), 1, Integer::sum);
        }
        entradasSolas.forEach((s, cantidad) ->
                lineaSuelta(p, productoDisponible(s.segundo(), "ENTRADA", "la entrada"), Eleccion.NINGUNA, null, null,
                        cantidad, s.nota(), entradaLlevar, extras));
        segundosSolos.forEach((s, cantidad) ->
                lineaSuelta(p, productoDisponible(s.segundo(), "SEGUNDO", "el segundo"), s.eleccion(), menestraId, guarnicionId,
                        cantidad, s.nota(), segundoLlevar, extras));

        // Platos a la carta: iguales con lo mismo elegido van juntos (2× Lomo saltado)
        Map<Solo, Integer> platosCarta = new LinkedHashMap<>();
        for (int i = 0; i < carta.size(); i++) {
            Eleccion e = eleccionesCarta != null && i < eleccionesCarta.size() && eleccionesCarta.get(i) != null
                    ? eleccionesCarta.get(i) : Eleccion.NINGUNA;
            platosCarta.merge(new Solo(carta.get(i), e, notaDe(notasCarta, i, nota)), 1, Integer::sum);
        }
        platosCarta.forEach((s, cantidad) ->
                lineaSuelta(p, productoDisponible(s.segundo(), "CARTA", "el plato a la carta"), s.eleccion(), null, null,
                        cantidad, s.nota(), segundoLlevar, extras));

        ocuparMesa(p);
        recalcularTotal(p);
        publicar(p, true);
    }

    /** La nota del plato i; si no tiene, la nota general (páginas viejas). Vacía = sin nota. */
    private static String notaDe(List<String> notas, int i, String general) {
        String n = notas != null && i < notas.size() ? notas.get(i) : null;
        if (n != null && !n.isBlank()) return n.trim();
        return general == null || general.isBlank() ? null : general.trim();
    }

    private static void ocuparMesa(Pedido p) {
        if (p.getMesa() != null) p.getMesa().setEstado(EstadoMesa.OCUPADA);
    }

    /** Producto suelto: entrada sola, segundo solo, plato a la carta, bebida, adicional... */
    public void agregarSuelto(Integer pedidoId, Integer productoId, Eleccion eleccion,
                              Integer menestraId, Integer guarnicionId, Integer cantidad, String nota,
                              boolean paraLlevar, List<String> extras) {
        Pedido p = pedidoAbierto(pedidoId);
        Producto producto = productoDisponible(productoId, null, "el producto");
        lineaSuelta(p, producto, eleccion, menestraId, guarnicionId, cantidad, nota, paraLlevar, extras);
        ocuparMesa(p);
        recalcularTotal(p);
        publicar(p, producto.getCategoria().getVaACocina());
    }

    /**
     * Varios productos de una vez con contador (2 Inca Kola, 1 lomo saltado, 3 tápers...).
     * Llegan repetidos en el orden en que se tocaron: [5, 5, 7], y cada uno trae su elección
     * (presa, carne, doble) en el mismo orden. Iguales con lo mismo elegido se juntan en una línea.
     * Menestra y guarnición van en los segundos. Si algo no alcanza, no se guarda nada.
     */
    public void agregarSueltos(Integer pedidoId, List<Integer> productoIds, List<Eleccion> elecciones,
                               Integer menestraId, Integer guarnicionId, String nota,
                               boolean paraLlevar, List<String> extras) {
        agregarSueltos(pedidoId, productoIds, elecciones, menestraId, guarnicionId, nota, null, paraLlevar, extras);
    }

    /** Igual, con una nota por cada producto tocado (en el mismo orden). Iguales con distinta nota van aparte. */
    public void agregarSueltos(Integer pedidoId, List<Integer> productoIds, List<Eleccion> elecciones,
                               Integer menestraId, Integer guarnicionId, String nota, List<String> notas,
                               boolean paraLlevar, List<String> extras) {
        Pedido p = pedidoAbierto(pedidoId);
        List<Integer> ids = productoIds == null ? List.of() : productoIds.stream().filter(java.util.Objects::nonNull).toList();
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("Toca al menos un producto.");
        }
        if (ids.size() > MAXIMO_POR_VEZ) {
            throw new IllegalArgumentException("Máximo " + MAXIMO_POR_VEZ + " productos por vez.");
        }
        record Plato(Integer producto, Eleccion eleccion, String nota) { }
        Map<Plato, Integer> cuenta = new LinkedHashMap<>();
        for (int i = 0; i < ids.size(); i++) {
            Eleccion e = elecciones != null && i < elecciones.size() && elecciones.get(i) != null
                    ? elecciones.get(i) : Eleccion.NINGUNA;
            cuenta.merge(new Plato(ids.get(i), e, notaDe(notas, i, nota)), 1, Integer::sum);
        }
        boolean aCocina = false;
        for (var e : cuenta.entrySet()) {
            Producto producto = productoDisponible(e.getKey().producto(), null, "el producto");
            lineaSuelta(p, producto, e.getKey().eleccion(), menestraId, guarnicionId, e.getValue(), e.getKey().nota(), paraLlevar, extras);
            aCocina |= producto.getCategoria().getVaACocina();
        }
        ocuparMesa(p);
        recalcularTotal(p);
        publicar(p, aCocina);
    }

    /**
     * Una línea de menú (entrada + segundo) al precio del menú (salón o llevar) más los recargos.
     * La entrada y el segundo pueden ir para llevar por separado (sopa aquí, segundo en táper).
     */
    private void lineaMenu(Pedido p, Integer entradaId, Integer segundoId, Eleccion eleccion,
                           Integer menestraId, Integer guarnicionId, Integer cantidad, String nota,
                           boolean entradaLlevar, boolean segundoLlevar, List<String> extras) {
        Producto entrada = productoDisponible(entradaId, "ENTRADA", "la entrada");
        Producto segundo = productoDisponible(segundoId, "SEGUNDO", "el segundo");
        armarMenu(p, entrada, segundo, eleccion, menestraId, guarnicionId, cantidad, nota,
                entradaLlevar, segundoLlevar, extras, true);
    }

    /** El precio de un menú: el del salón o el de llevar (si algo va en táper), más los recargos de sus platos. */
    private BigDecimal precioDeMenu(Pedido p, Producto entrada, Producto segundo, boolean algoLlevar) {
        boolean llevar = algoLlevar || p.getTipo() == TipoPedido.LLEVAR;
        return precioMenu(llevar ? TipoPedido.LLEVAR : p.getTipo())
                .add(entrada.getRecargoMenu())
                .add(segundo.getRecargoMenu());
    }

    /** Arma y guarda la línea del menú. descontarEntrada = false si la entrada ya se descontó (se pidió antes). */
    private PedidoDetalle armarMenu(Pedido p, Producto entrada, Producto segundo, Eleccion eleccion,
                                    Integer menestraId, Integer guarnicionId, Integer cantidad, String nota,
                                    boolean entradaLlevar, boolean segundoLlevar, List<String> extras,
                                    boolean descontarEntrada) {
        boolean todoLlevar = p.getTipo() == TipoPedido.LLEVAR;
        boolean llevaEntrada = todoLlevar || entradaLlevar;
        boolean llevaSegundo = todoLlevar || segundoLlevar;

        // Si algo del menú va en táper, se cobra al precio para llevar, aunque sea de una mesa
        BigDecimal precio = precioDeMenu(p, entrada, segundo, llevaEntrada || llevaSegundo);

        PedidoDetalle d = nuevaLinea(p, TipoLinea.MENU, segundo, cantidad, precio, nota);
        d.setEntrada(entrada);
        marcarParaLlevar(d, llevaSegundo, llevaEntrada, extras);
        aplicarEleccion(d, segundo, eleccion);
        // Cada plato con su acompañamiento (milanesa con papas fritas, la otra con frejoles)
        // (solo en los platos marcados "Menestra y guarnición" en la Carta)
        if (Boolean.TRUE.equals(segundo.getLlevaAcompanamiento())) {
            Eleccion el = eleccion == null ? Eleccion.NINGUNA : eleccion;
            d.setMenestra(acompanamiento(el.menestraO(menestraId), TipoAcompanamiento.MENESTRA));
            d.setGuarnicion(acompanamiento(el.guarnicionO(guarnicionId), TipoAcompanamiento.GUARNICION));
        }

        // Descontar lo que se usa (si algo no alcanza, no se guarda nada)
        if (descontarEntrada) descontarProducto(entrada, d.getCantidad());
        descontarProducto(segundo, d.getCantidad());
        descontarPresas(segundo, d, d.getCantidad());
        return detalleRepository.save(d);
    }

    /**
     * Lo que se pidió suelto en este pedido y todavía puede volverse menú: entradas solas, o segundos solos
     * que la cocina aún no termina (si el segundo ya salió, la entrada nueva va aparte).
     * Un plato por cada porción (2× Sopa = dos veces la misma línea), del más antiguo al más nuevo.
     */
    private java.util.Deque<PedidoDetalle> sueltosParaCompletar(Pedido p, String categoria) {
        java.util.Deque<PedidoDetalle> platos = new java.util.ArrayDeque<>();
        for (PedidoDetalle d : detalleRepository.findDelPedido(p.getId())) {
            if (d.getTipoLinea() != TipoLinea.SUELTO || d.getEstado() == EstadoDetalle.ANULADO
                    || !categoria.equals(d.getProducto().getCategoria().getCodigo())) continue;
            if ("SEGUNDO".equals(categoria)
                    && d.getEstado() != EstadoDetalle.PENDIENTE && d.getEstado() != EstadoDetalle.EN_PREPARACION) continue;
            for (int i = 0; i < d.getCantidad(); i++) platos.add(d);
        }
        return platos;
    }

    /**
     * Ya había pedido la entrada sola (la sopa) y ahora pide el segundo: queda un menú.
     * Va como línea nueva, para que la cocina vea el segundo como pedido nuevo; la entrada sale de su línea suelta
     * (no se vuelve a descontar) y, si ya estaba lista o servida, el menú la trae como lista.
     */
    private void completarConSegundo(Pedido p, PedidoDetalle entradaSola, Integer segundoId, Eleccion eleccion,
                                     Integer menestraId, Integer guarnicionId, String nota,
                                     boolean segundoLlevar, List<String> extras) {
        Producto segundo = productoDisponible(segundoId, "SEGUNDO", "el segundo");
        boolean entradaLista = entradaSola.getEstado() == EstadoDetalle.LISTO
                || entradaSola.getEstado() == EstadoDetalle.ENTREGADO;
        // La nota de la entrada solo importa si la cocina aún no la hace
        String notaMenu = entradaLista || entradaSola.getNota() == null ? nota
                : unirNotas(nota, "Entrada: " + entradaSola.getNota());
        PedidoDetalle menu = armarMenu(p, entradaSola.getProducto(), segundo, eleccion, menestraId, guarnicionId, 1,
                notaMenu, Boolean.TRUE.equals(entradaSola.getParaLlevar()), segundoLlevar,
                juntarExtras(entradaSola.getExtras(), extras), false);
        menu.setEntradaLista(entradaLista);
        quitarUnaPorcion(entradaSola);
    }

    /**
     * Ya había pedido el segundo solo (y la cocina aún no lo termina) y ahora pide la entrada: ese segundo
     * pasa a ser menú, al precio del menú. Se queda con su presa, carne y acompañamiento.
     */
    private void completarConEntrada(Pedido p, PedidoDetalle segundoSolo, Integer entradaId, String nota,
                                     boolean entradaLlevar, List<String> extras) {
        Producto entrada = productoDisponible(entradaId, "ENTRADA", "la entrada");
        PedidoDetalle menu = segundoSolo.getCantidad() > 1 ? separarUno(segundoSolo) : segundoSolo;
        boolean llevaEntrada = p.getTipo() == TipoPedido.LLEVAR || entradaLlevar;
        menu.setEntrada(entrada);
        menu.setTipoLinea(TipoLinea.MENU);
        marcarParaLlevar(menu, Boolean.TRUE.equals(menu.getParaLlevar()), llevaEntrada,
                juntarExtras(menu.getExtras(), extras));
        menu.setPrecioUnitario(precioDeMenu(p, entrada, menu.getProducto(), menu.isAlgoParaLlevar())
                .add(precioExtraDoble().multiply(BigDecimal.valueOf(menu.getDobles()))));
        if (nota != null) menu.setNota(recortar(unirNotas(menu.getNota(), "Entrada: " + nota), 150));
        menu.setEntradaLista(false);
        menu.setEditado(true);
        descontarProducto(entrada, 1);
    }

    /** Saca una porción de una línea suelta que pasó a un menú; si era la única, la línea se va. */
    private void quitarUnaPorcion(PedidoDetalle d) {
        if (d.getCantidad() > 1) {
            d.setCantidad(d.getCantidad() - 1);
            d.setEditado(true);
        } else {
            detalleRepository.delete(d);
        }
    }

    private static String unirNotas(String a, String b) {
        if (a == null || a.isBlank()) return b;
        if (b == null || b.isBlank()) return a;
        return a.trim() + " · " + b.trim();
    }

    /** Los extras de la bolsa que ya tenía la línea más los nuevos, sin repetir. */
    private static List<String> juntarExtras(String yaTenia, List<String> nuevos) {
        java.util.Set<String> todos = new java.util.LinkedHashSet<>();
        if (yaTenia != null) {
            for (String x : yaTenia.split(",")) if (!x.isBlank()) todos.add(x.trim());
        }
        if (nuevos != null) todos.addAll(nuevos);
        return new ArrayList<>(todos);
    }

    /** Una línea suelta al precio del producto (más el extra si la presa o carne es doble). */
    private void lineaSuelta(Pedido p, Producto producto, Eleccion eleccion, Integer menestraId,
                             Integer guarnicionId, Integer cantidad, String nota, boolean paraLlevar, List<String> extras) {
        PedidoDetalle d = nuevaLinea(p, TipoLinea.SUELTO, producto, cantidad, producto.getPrecio(), nota);
        marcarParaLlevar(d, paraLlevar || p.getTipo() == TipoPedido.LLEVAR, false, extras);
        aplicarEleccion(d, producto, eleccion);
        // Menestra y guarnición solo en los segundos que las llevan (cada plato con la suya)
        if ("SEGUNDO".equals(producto.getCategoria().getCodigo())
                && Boolean.TRUE.equals(producto.getLlevaAcompanamiento())) {
            Eleccion el = eleccion == null ? Eleccion.NINGUNA : eleccion;
            d.setMenestra(acompanamiento(el.menestraO(menestraId), TipoAcompanamiento.MENESTRA));
            d.setGuarnicion(acompanamiento(el.guarnicionO(guarnicionId), TipoAcompanamiento.GUARNICION));
        }
        descontarProducto(producto, d.getCantidad());
        descontarPresas(producto, d, d.getCantidad());
        detalleRepository.save(d);
    }

    /**
     * Pone la presa y la carne del plato (y la segunda, si es doble) y suma el extra por cada doble.
     * La segunda solo vale si el plato lleva presa/carne y ya se eligió la primera.
     */
    private void aplicarEleccion(PedidoDetalle d, Producto producto, Eleccion e) {
        Eleccion el = e == null ? Eleccion.NINGUNA : e;
        d.setPresa(presaPara(producto, el.presaId()));
        d.setPresa2(d.getPresa() != null && el.presa2Id() != null ? presaPara(producto, el.presa2Id()) : null);
        d.setCarne(carnePara(producto, el.carneId()));
        d.setCarne2((d.getCarne() != null || producto.isCarneAdicional()) && el.carne2Id() != null
                ? carneExtraPara(producto, el.carne2Id()) : null);
        if (d.isDoble()) {
            d.setPrecioUnitario(d.getPrecioUnitario().add(precioExtraDoble().multiply(BigDecimal.valueOf(d.getDobles()))));
        }
    }

    /** Lo que se cobra por cada presa o carne extra (presa doble). */
    private BigDecimal precioExtraDoble() {
        return catalogoService.precioMenu(CatalogoService.PRECIO_PRESA_EXTRA);
    }

    // =====================================================
    //  Cambiar estado de líneas
    // =====================================================

    /**
     * Quitar una línea de la cuenta, también si la cocina ya la empezó o ya salió.
     * Si la cocina no la empezó, la porción vuelve a estar disponible; si ya la empezó, no.
     */
    public Integer anularLinea(Integer detalleId) {
        PedidoDetalle d = linea(detalleId);
        Pedido p = d.getPedido();
        if (p.getEstado() != EstadoPedido.ABIERTO) {
            throw new IllegalArgumentException("El pedido ya está cerrado.");
        }
        if (d.getEstado() == EstadoDetalle.ANULADO) {
            throw new IllegalArgumentException("Esa línea ya estaba quitada.");
        }
        boolean cocinaLaEmpezo = d.getEstado() != EstadoDetalle.PENDIENTE;
        if (!cocinaLaEmpezo) {
            devolverStock(d);
        }
        d.setEstado(EstadoDetalle.ANULADO);
        recalcularTotal(p);
        // Si la cocina ya la estaba haciendo, suena el aviso para que se enteren
        publicar(p, cocinaLaEmpezo && d.getProducto().getCategoria().getVaACocina());
        return p.getId();
    }

    /**
     * Quitar UN plato de la comanda, como en la cocina: parte = "entrada" (solo la entrada del menú),
     * "segundo" (solo el segundo del menú) o "todo". Si la línea tiene 2 o más, se quita uno solo.
     * Del menú queda lo otro, a su precio suelto (sin entrada: segundo solo; sin segundo: entrada sola).
     */
    public Integer quitarPlato(Integer detalleId, String parte) {
        PedidoDetalle d = linea(detalleId);
        Pedido p = d.getPedido();
        if (p.getEstado() != EstadoPedido.ABIERTO) {
            throw new IllegalArgumentException("El pedido ya está cerrado.");
        }
        if (d.getEstado() == EstadoDetalle.ANULADO) {
            throw new IllegalArgumentException("Ese plato ya estaba quitado.");
        }
        boolean esMenu = d.getTipoLinea() == TipoLinea.MENU && d.getEntrada() != null;
        String que = parte == null ? "todo" : parte.trim().toLowerCase();
        if (!esMenu || "todo".equals(que)) {
            if (d.getCantidad() <= 1) {
                return anularLinea(detalleId);
            }
            // Uno de varios: la línea queda con uno menos
            boolean cocinaLaEmpezo = d.getEstado() != EstadoDetalle.PENDIENTE;
            if (!cocinaLaEmpezo) {
                devolverPorciones(d.getProducto(), 1);
                if (d.getEntrada() != null) devolverPorciones(d.getEntrada(), 1);
                devolverPresas(d, 1);
            }
            d.setCantidad(d.getCantidad() - 1);
            d.setEditado(true);
            recalcularTotal(p);
            publicar(p, cocinaLaEmpezo && d.getProducto().getCategoria().getVaACocina());
            return p.getId();
        }
        if ("entrada".equals(que)) {
            quitarEntradaDelMenu(d);
        } else if ("segundo".equals(que)) {
            quitarSegundoDelMenu(d);
        } else {
            throw new IllegalArgumentException("¿Qué parte quieres quitar?");
        }
        recalcularTotal(p);
        publicar(p, true);
        return p.getId();
    }

    /** Del menú se quita la entrada: el segundo queda solo, a su precio suelto. */
    private void quitarEntradaDelMenu(PedidoDetalle d) {
        Producto entrada = d.getEntrada();
        // La entrada vuelve a estar disponible si todavía no salió
        if (!Boolean.TRUE.equals(d.getEntradaLista()) && d.getEstado() != EstadoDetalle.ENTREGADO) {
            devolverPorciones(entrada, 1);
        }
        BigDecimal precioSolo = d.getProducto().getPrecio()
                .add(precioExtraDoble().multiply(BigDecimal.valueOf(d.getDobles())));
        PedidoDetalle solo = d.getCantidad() > 1 ? separarUno(d) : d;
        solo.setEntrada(null);
        solo.setEntradaLlevar(false);
        solo.setEntradaLista(false);
        solo.setTipoLinea(TipoLinea.SUELTO);
        solo.setPrecioUnitario(precioSolo);
        if (!solo.isAlgoParaLlevar()) solo.setExtras(null);
        solo.setEditado(true);
    }

    /** Del menú se quita el segundo: la entrada queda sola, a su precio suelto. */
    private void quitarSegundoDelMenu(PedidoDetalle d) {
        Producto entrada = d.getEntrada();
        // El segundo vuelve a estar disponible si la cocina no lo empezó
        if (d.getEstado() == EstadoDetalle.PENDIENTE) {
            devolverPorciones(d.getProducto(), 1);
            devolverPresas(d, 1);
        }
        boolean entradaLista = Boolean.TRUE.equals(d.getEntradaLista());
        EstadoDetalle estado = d.getEstado() == EstadoDetalle.ENTREGADO ? EstadoDetalle.ENTREGADO
                : (entradaLista ? EstadoDetalle.LISTO : EstadoDetalle.PENDIENTE);
        boolean llevar = Boolean.TRUE.equals(d.getEntradaLlevar()) || d.getPedido().getTipo() == TipoPedido.LLEVAR;
        PedidoDetalle sola = d.getCantidad() > 1 ? separarUno(d) : d;
        sola.setProducto(entrada);
        sola.setEntrada(null);
        sola.setTipoLinea(TipoLinea.SUELTO);
        sola.setPrecioUnitario(entrada.getPrecio());
        sola.setPresa(null);
        sola.setPresa2(null);
        sola.setCarne(null);
        sola.setCarne2(null);
        sola.setMenestra(null);
        sola.setGuarnicion(null);
        sola.setNota(null);   // la nota era del segundo
        sola.setParaLlevar(llevar);
        sola.setEntradaLlevar(false);
        sola.setEntradaLista(false);
        if (!llevar) sola.setExtras(null);
        sola.setEstado(estado);
        sola.setEditado(true);
    }

    /** Saca un plato de una línea de varios (2× queda 1×) y lo devuelve como línea nueva de 1. */
    private PedidoDetalle separarUno(PedidoDetalle d) {
        d.setCantidad(d.getCantidad() - 1);
        d.setEditado(true);
        PedidoDetalle n = new PedidoDetalle();
        n.setPedido(d.getPedido());
        n.setTipoLinea(d.getTipoLinea());
        n.setProducto(d.getProducto());
        n.setEntrada(d.getEntrada());
        n.setPresa(d.getPresa());
        n.setPresa2(d.getPresa2());
        n.setCarne(d.getCarne());
        n.setCarne2(d.getCarne2());
        n.setMenestra(d.getMenestra());
        n.setGuarnicion(d.getGuarnicion());
        n.setCantidad(1);
        n.setPrecioUnitario(d.getPrecioUnitario());
        n.setNota(d.getNota());
        n.setParaLlevar(d.getParaLlevar());
        n.setEntradaLlevar(d.getEntradaLlevar());
        n.setExtras(d.getExtras());
        n.setEstado(d.getEstado());
        n.setEntradaLista(d.getEntradaLista());
        n.setEditado(true);
        return detalleRepository.save(n);
    }

    private void devolverPresas(PedidoDetalle d, int n) {
        if (d.getPresa() != null) productoPresaRepository.devolver(d.getProducto().getId(), d.getPresa().getId(), n);
        if (d.getPresa2() != null) productoPresaRepository.devolver(d.getProducto().getId(), d.getPresa2().getId(), n);
        devolverCarnes(d, n);
    }

    /**
     * Cambiar una línea ya enviada: cantidad, nota, entrada (en un menú), presa, carne, menestra o guarnición.
     * Se devuelve lo que usaba y se descuenta lo nuevo; si algo no alcanza, no se cambia nada.
     * La cocina la ve marcada como "Cambió".
     */
    public Integer editarLinea(Integer detalleId, Integer cantidad, String nota, Integer entradaId, Integer presaId,
                               Integer presa2Id, Integer carneId, Integer carne2Id, Integer menestraId, Integer guarnicionId,
                               Boolean platoLlevar, Boolean entradaLlevar) {
        return editarLinea(detalleId, cantidad, nota, entradaId, null, presaId, presa2Id, carneId, carne2Id,
                menestraId, guarnicionId, platoLlevar, entradaLlevar);
    }

    /**
     * conEntrada: null = no se toca; false = se quita la entrada (el menú pasa a ser segundo solo);
     * true = lleva la entrada elegida (un segundo solo pasa a ser menú).
     */
    public Integer editarLinea(Integer detalleId, Integer cantidad, String nota, Integer entradaId, Boolean conEntrada,
                               Integer presaId, Integer presa2Id, Integer carneId, Integer carne2Id,
                               Integer menestraId, Integer guarnicionId,
                               Boolean platoLlevar, Boolean entradaLlevar) {
        return editarLinea(detalleId, null, cantidad, nota, entradaId, conEntrada, presaId, presa2Id, carneId, carne2Id,
                menestraId, guarnicionId, platoLlevar, entradaLlevar);
    }

    /**
     * productoId: cambiar el plato por otro de lo mismo (otro segundo en el menú, otra entrada suelta,
     * otro plato a la carta). Se elige de nuevo lo que pida el plato nuevo (presa, carne, acompañamiento).
     */
    public Integer editarLinea(Integer detalleId, Integer productoId, Integer cantidad, String nota, Integer entradaId,
                               Boolean conEntrada, Integer presaId, Integer presa2Id, Integer carneId, Integer carne2Id,
                               Integer menestraId, Integer guarnicionId,
                               Boolean platoLlevar, Boolean entradaLlevar) {
        PedidoDetalle d = linea(detalleId);
        Pedido p = d.getPedido();
        if (p.getEstado() != EstadoPedido.ABIERTO) {
            throw new IllegalArgumentException("El pedido ya está cerrado.");
        }
        if (d.getEstado() == EstadoDetalle.ANULADO || d.getEstado() == EstadoDetalle.ENTREGADO) {
            throw new IllegalArgumentException("Esa línea ya no se puede cambiar.");
        }
        int cant = cantidad == null ? d.getCantidad() : cantidad;
        if (cant < 1 || cant > CANTIDAD_MAXIMA) {
            throw new IllegalArgumentException("La cantidad debe estar entre 1 y " + CANTIDAD_MAXIMA + ".");
        }
        Producto producto = d.getProducto();

        // 1. Devolver lo que usaba la línea
        devolverStock(d);

        // 2. Lo nuevo (si es lo mismo de antes, no se vuelve a validar: quizá ya no está "disponible hoy")
        if (d.getTipoLinea() == TipoLinea.MENU && entradaId != null && !entradaId.equals(idDe(d.getEntrada()))) {
            Producto nueva = productoDisponible(entradaId, "ENTRADA", "la entrada");
            d.setPrecioUnitario(d.getPrecioUnitario().subtract(d.getEntrada().getRecargoMenu()).add(nueva.getRecargoMenu()));
            d.setEntrada(nueva);
        }
        int doblesAntes = d.getDobles();
        // Otro plato en lugar de este (milanesa en vez de tallarines): mismo menú, se elige todo de nuevo
        if (productoId != null && !productoId.equals(producto.getId())) {
            String categoria = d.getTipoLinea() == TipoLinea.MENU ? "SEGUNDO" : producto.getCategoria().getCodigo();
            Producto nuevo = productoDisponible(productoId, categoria, "el plato");
            BigDecimal precio = d.getTipoLinea() == TipoLinea.MENU
                    ? d.getPrecioUnitario().subtract(producto.getRecargoMenu()).add(nuevo.getRecargoMenu())
                    : d.getPrecioUnitario().subtract(producto.getPrecio()).add(nuevo.getPrecio());
            d.setPrecioUnitario(precio);
            d.setProducto(nuevo);
            d.setPresa(null);
            d.setPresa2(null);
            d.setCarne(null);
            d.setCarne2(null);
            d.setMenestra(null);
            d.setGuarnicion(null);
            producto = nuevo;
        }
        if (producto.getLlevaPresa() && !java.util.Objects.equals(presaId, idDe(d.getPresa()))) {
            d.setPresa(presaPara(producto, presaId));
        }
        if (producto.getLlevaPresa() && !java.util.Objects.equals(presa2Id, idDe(d.getPresa2()))) {
            d.setPresa2(presa2Id == null ? null : presaPara(producto, presa2Id));
        }
        if (producto.getLlevaCarne() && !java.util.Objects.equals(carneId, idDe(d.getCarne()))) {
            d.setCarne(carnePara(producto, carneId));
        }
        if ((producto.getLlevaCarne() || producto.isCarneAdicional())
                && !java.util.Objects.equals(carne2Id, idDe(d.getCarne2()))) {
            d.setCarne2(carne2Id == null ? null : carneExtraPara(producto, carne2Id));
        }
        // Presa o carne doble: se suma (o se quita) el extra
        int doblesAhora = d.getDobles();
        if (doblesAhora != doblesAntes) {
            d.setPrecioUnitario(d.getPrecioUnitario()
                    .add(precioExtraDoble().multiply(BigDecimal.valueOf(doblesAhora - doblesAntes))));
        }
        boolean esSegundo = "SEGUNDO".equals(producto.getCategoria().getCodigo());
        if (esSegundo) {
            if (!java.util.Objects.equals(menestraId, idDe(d.getMenestra()))) {
                d.setMenestra(acompanamiento(menestraId, TipoAcompanamiento.MENESTRA));
            }
            if (!java.util.Objects.equals(guarnicionId, idDe(d.getGuarnicion()))) {
                d.setGuarnicion(acompanamiento(guarnicionId, TipoAcompanamiento.GUARNICION));
            }
        }
        d.setCantidad(cant);
        String n = nota == null ? "" : nota.trim();
        d.setNota(n.isEmpty() ? null : recortar(n, 150));

        // Para llevar (en un pedido para llevar, todo va en táper y no se cambia)
        if (p.getTipo() != TipoPedido.LLEVAR && (platoLlevar != null || entradaLlevar != null)) {
            boolean antes = d.isAlgoParaLlevar();
            if (platoLlevar != null) d.setParaLlevar(platoLlevar);
            if (entradaLlevar != null) d.setEntradaLlevar(d.getEntrada() != null && entradaLlevar);
            boolean ahora = d.isAlgoParaLlevar();
            if (!ahora) d.setExtras(null);
            // El menú cambia de precio si pasa de salón a llevar o al revés
            if (d.getTipoLinea() == TipoLinea.MENU && antes != ahora) {
                BigDecimal diferencia = precioMenu(TipoPedido.LLEVAR).subtract(precioMenu(TipoPedido.SALON));
                d.setPrecioUnitario(ahora ? d.getPrecioUnitario().add(diferencia) : d.getPrecioUnitario().subtract(diferencia));
            }
        }

        // Quitar la entrada: el menú pasa a ser segundo solo, a su precio suelto
        boolean esSegundo2 = "SEGUNDO".equals(producto.getCategoria().getCodigo());
        if (Boolean.FALSE.equals(conEntrada) && d.getTipoLinea() == TipoLinea.MENU) {
            d.setEntrada(null);
            d.setEntradaLlevar(false);
            d.setEntradaLista(false);
            d.setTipoLinea(TipoLinea.SUELTO);
            d.setPrecioUnitario(producto.getPrecio().add(precioExtraDoble().multiply(BigDecimal.valueOf(d.getDobles()))));
            if (!d.isAlgoParaLlevar()) d.setExtras(null);
        }
        // Ponerle entrada a un segundo solo: pasa a ser menú, al precio del menú (salón o llevar)
        if (Boolean.TRUE.equals(conEntrada) && entradaId != null && d.getTipoLinea() == TipoLinea.SUELTO && esSegundo2) {
            Producto entrada = productoDisponible(entradaId, "ENTRADA", "la entrada");
            d.setEntrada(entrada);
            d.setTipoLinea(TipoLinea.MENU);
            boolean llevar = p.getTipo() == TipoPedido.LLEVAR || d.isAlgoParaLlevar();
            d.setPrecioUnitario(precioMenu(llevar ? TipoPedido.LLEVAR : p.getTipo())
                    .add(entrada.getRecargoMenu())
                    .add(producto.getRecargoMenu())
                    .add(precioExtraDoble().multiply(BigDecimal.valueOf(d.getDobles()))));
        }

        // 3. Descontar lo nuevo
        if (d.getEntrada() != null) {
            descontarProducto(d.getEntrada(), cant);
        }
        descontarProducto(producto, cant);
        descontarPresas(producto, d, cant);

        d.setEditado(true);
        recalcularTotal(p);
        publicar(p, producto.getCategoria().getVaACocina());
        return p.getId();
    }

    private static Integer idDe(Object entidad) {
        if (entidad == null) return null;
        if (entidad instanceof Producto x) return x.getId();
        if (entidad instanceof Presa x) return x.getId();
        if (entidad instanceof Carne x) return x.getId();
        if (entidad instanceof Acompanamiento x) return x.getId();
        throw new IllegalArgumentException("Tipo no esperado");
    }

    /** El mozo entrega en la mesa: si está LISTO, o si no pasa por cocina (bebidas, tápers). */
    public Integer entregarLinea(Integer detalleId) {
        PedidoDetalle d = linea(detalleId);
        boolean vaACocina = d.getProducto().getCategoria().getVaACocina();
        boolean puede = d.getEstado() == EstadoDetalle.LISTO
                || (!vaACocina && d.getEstado() == EstadoDetalle.PENDIENTE);
        if (!puede) {
            throw new IllegalArgumentException("Esa línea todavía no está lista.");
        }
        d.setEstado(EstadoDetalle.ENTREGADO);
        publicar(d.getPedido(), false);
        return d.getPedido().getId();
    }

    /** Cocina: PENDIENTE -> EN_PREPARACION -> LISTO */
    public void avanzarEnCocina(Integer detalleId) {
        PedidoDetalle d = linea(detalleId);
        switch (d.getEstado()) {
            case PENDIENTE -> d.setEstado(EstadoDetalle.EN_PREPARACION);
            case EN_PREPARACION -> {
                d.setEstado(EstadoDetalle.LISTO);
                if (d.getEntrada() != null) d.setEntradaLista(true);   // si sale el segundo, la entrada ya salió
            }
            default -> throw new IllegalArgumentException("Esa línea ya no está en cocina.");
        }
        d.setEditado(false);   // la cocina ya vio el cambio
        publicar(d.getPedido(), false);
    }

    /** Cocina: avanza varias líneas iguales de una vez (una fila agrupada del ticket). */
    public void avanzarVarias(List<Integer> detalleIds) {
        if (detalleIds == null || detalleIds.isEmpty()) {
            throw new IllegalArgumentException("No hay nada que avanzar.");
        }
        for (Integer id : detalleIds) {
            avanzarEnCocina(id);
        }
    }

    /** Cocina: marca (o desmarca) como lista la entrada de varios menús iguales a la vez. */
    public void cambiarEntradaLista(List<Integer> detalleIds) {
        if (detalleIds == null || detalleIds.isEmpty()) {
            throw new IllegalArgumentException("No hay nada que marcar.");
        }
        boolean nuevo = !GrupoCocina.hecha(linea(detalleIds.get(0)));
        for (Integer id : detalleIds) {
            PedidoDetalle d = linea(id);
            if (d.getEstado() == EstadoDetalle.ANULADO || d.getEstado() == EstadoDetalle.ENTREGADO) {
                continue;
            }
            if (d.getEntrada() != null) {
                d.setEntradaLista(nuevo);                       // entrada de un menú
            } else if (nuevo && "ENTRADA".equals(d.getProducto().getCategoria().getCodigo())) {
                d.setEstado(EstadoDetalle.LISTO);              // entrada suelta: sale de la cocina
            }
            d.setEditado(false);
            publicar(d.getPedido(), false);
        }
    }

    /** Cocina: la entrada de un menú está lista (sale antes que el segundo). Tocar otra vez la desmarca. */
    public void cambiarEntradaLista(Integer detalleId) {
        PedidoDetalle d = linea(detalleId);
        if (d.getEntrada() == null) {
            throw new IllegalArgumentException("Esa línea no tiene entrada.");
        }
        if (d.getEstado() == EstadoDetalle.ANULADO || d.getEstado() == EstadoDetalle.ENTREGADO) {
            throw new IllegalArgumentException("Esa línea ya no está en cocina.");
        }
        d.setEntradaLista(!d.getEntradaLista());
        publicar(d.getPedido(), false);
    }

    /** Cocina: marca como LISTO todo lo pendiente de un pedido. */
    public void todoListo(Integer pedidoId) {
        Pedido p = pedido(pedidoId);
        for (PedidoDetalle d : detalleRepository.findDelPedido(pedidoId)) {
            boolean enCocina = d.getEstado() == EstadoDetalle.PENDIENTE || d.getEstado() == EstadoDetalle.EN_PREPARACION;
            if (enCocina && d.getProducto().getCategoria().getVaACocina()) {
                d.setEstado(EstadoDetalle.LISTO);
                if (d.getEntrada() != null) d.setEntradaLista(true);
                d.setEditado(false);
            }
        }
        publicar(p, false);
    }

    // =====================================================
    //  Mover y juntar mesas
    // =====================================================

    /** Mesas activas sin pedido abierto, en el orden del mapa (para "Pasar a otra mesa"). */
    @Transactional(readOnly = true)
    public List<Mesa> mesasLibres() {
        Set<Integer> conLineas = idsConLineas();
        var ocupadas = pedidoRepository.findConMesaPorEstado(EstadoPedido.ABIERTO).stream()
                .filter(p -> p.getMesa() != null && conLineas.contains(p.getId()))
                .map(p -> p.getMesa().getId())
                .collect(Collectors.toSet());
        return mesaRepository.findAll().stream()
                .filter(Mesa::getActivo)
                .filter(m -> !ocupadas.contains(m.getId()))
                .sorted(Comparator.comparing((Mesa m) -> ordenZona(m.getZona())).thenComparing(Mesa::getNumero))
                .toList();
    }

    /** Otras mesas con pedido abierto (para "Juntar con otra mesa"). */
    @Transactional(readOnly = true)
    public List<Pedido> otrasMesasAbiertas(Integer pedidoId) {
        Set<Integer> conLineas = idsConLineas();
        return pedidoRepository.findConMesaPorEstado(EstadoPedido.ABIERTO).stream()
                .filter(p -> p.getTipo() == TipoPedido.SALON && p.getMesa() != null && conLineas.contains(p.getId()))
                .filter(p -> !p.getId().equals(pedidoId))
                .sorted(Comparator.comparing((Pedido p) -> ordenZona(p.getMesa().getZona()))
                        .thenComparing(p -> p.getMesa().getNumero()))
                .toList();
    }

    /** Pasa el pedido a otra mesa libre (A3 -> B2). La mesa anterior queda libre. */
    public Pedido moverMesa(Integer pedidoId, Integer mesaId) {
        Pedido p = pedidoAbierto(pedidoId);
        if (p.getTipo() != TipoPedido.SALON || p.getMesa() == null) {
            throw new IllegalArgumentException("Solo se pueden mover pedidos de una mesa.");
        }
        if (mesaId == null) {
            throw new IllegalArgumentException("Elige la mesa a la que se pasan.");
        }
        Mesa destino = mesaRepository.findById(mesaId)
                .orElseThrow(() -> new IllegalArgumentException("La mesa no existe."));
        if (destino.getId().equals(p.getMesa().getId())) {
            throw new IllegalArgumentException("El pedido ya está en la mesa " + destino.getCodigo() + ".");
        }
        if (!destino.getActivo()) {
            throw new IllegalArgumentException("La mesa " + destino.getCodigo() + " no está habilitada.");
        }
        // Si en la mesa de destino solo hay un pedido vacío (entraron y salieron), se descarta
        pedidoRepository.findFirstByMesaIdAndEstado(destino.getId(), EstadoPedido.ABIERTO)
                .ifPresent(o -> descartarSiVacio(o.getId()));
        if (pedidoRepository.findFirstByMesaIdAndEstado(destino.getId(), EstadoPedido.ABIERTO).isPresent()) {
            throw new IllegalArgumentException("La mesa " + destino.getCodigo()
                    + " está ocupada. Usa \"Juntar con otra mesa\" para unir las cuentas.");
        }
        p.getMesa().setEstado(EstadoMesa.LIBRE);
        destino.setEstado(EstadoMesa.OCUPADA);
        p.setMesa(destino);
        publicar(p, false);
        return p;
    }

    /**
     * Une la cuenta de otra mesa a este pedido: sus platos y sus pagos pasan aquí,
     * el otro pedido queda anulado (vacío) y su mesa queda libre.
     */
    public Pedido juntar(Integer pedidoId, Integer otroPedidoId) {
        if (otroPedidoId == null) {
            throw new IllegalArgumentException("Elige la mesa que se junta con esta.");
        }
        if (pedidoId.equals(otroPedidoId)) {
            throw new IllegalArgumentException("Elige otra mesa.");
        }
        Pedido destino = pedidoAbierto(pedidoId);
        Pedido origen = pedidoAbierto(otroPedidoId);
        if (destino.getTipo() != TipoPedido.SALON || origen.getTipo() != TipoPedido.SALON
                || destino.getMesa() == null || origen.getMesa() == null) {
            throw new IllegalArgumentException("Solo se pueden juntar pedidos de mesas.");
        }

        for (PedidoDetalle d : detalleRepository.findDelPedido(origen.getId())) {
            d.setPedido(destino);
        }
        for (Pago pago : pagoRepository.findByPedidoId(origen.getId())) {
            pago.setPedido(destino);
        }

        String codigoOrigen = origen.getMesa().getCodigo();
        origen.setTotal(BigDecimal.ZERO);
        origen.setEstado(EstadoPedido.ANULADO);
        origen.setCerradoEn(LocalDateTime.now());
        origen.setObservacion(recortar("Se juntó con la Mesa " + destino.getMesa().getCodigo()
                + " (pedido #" + destino.getId() + ").", 255));
        liberarMesa(origen);

        String nota = "Incluye la Mesa " + codigoOrigen + ".";
        String obs = destino.getObservacion();
        destino.setObservacion(recortar(obs == null || obs.isBlank() ? nota : obs + " " + nota, 255));
        recalcularTotal(destino);

        publicar(origen, false);
        publicar(destino, false);
        return destino;
    }

    // =====================================================
    //  Cerrar pedidos (lo usa la caja)
    // =====================================================

    public void marcarPagado(Pedido p) {
        p.setEstado(EstadoPedido.PAGADO);
        p.setCerradoEn(LocalDateTime.now());
        liberarMesa(p);
        publicar(p, false);
    }

    public void anularPedido(Integer pedidoId, boolean tienePagos) {
        Pedido p = pedidoAbierto(pedidoId);
        if (tienePagos) {
            throw new IllegalArgumentException("No se puede anular: el pedido ya tiene pagos registrados.");
        }
        for (PedidoDetalle d : detalleRepository.findDelPedido(pedidoId)) {
            if (d.getEstado() == EstadoDetalle.PENDIENTE) {
                devolverStock(d);   // la cocina no lo empezó: vuelve a estar disponible
            }
            if (d.getEstado() != EstadoDetalle.ENTREGADO) {
                d.setEstado(EstadoDetalle.ANULADO);
            }
        }
        p.setEstado(EstadoPedido.ANULADO);
        p.setCerradoEn(LocalDateTime.now());
        liberarMesa(p);
        publicar(p, false);
    }

    public BigDecimal recalcularTotal(Pedido p) {
        BigDecimal total = detalleRepository.sumarTotal(p.getId(), EstadoDetalle.ANULADO);
        if (p.getCostoDelivery() != null) {
            total = total.add(p.getCostoDelivery());
        }
        p.setTotal(total);
        return total;
    }

    /** Agrega un texto a la observación del pedido (sale arriba de la comanda). */
    public void anotar(Integer pedidoId, String texto) {
        Pedido p = pedidoAbierto(pedidoId);
        String obs = p.getObservacion();
        p.setObservacion(recortar(obs == null || obs.isBlank() ? texto : obs + " " + texto, 255));
        publicar(p, false);
    }

    /** Monto del delivery de un pedido para llevar (0 = lo recoge el cliente). */
    public void cambiarDelivery(Integer pedidoId, BigDecimal monto) {
        Pedido p = pedidoAbierto(pedidoId);
        if (p.getTipo() != TipoPedido.LLEVAR) {
            throw new IllegalArgumentException("El delivery solo va en pedidos para llevar.");
        }
        BigDecimal m = monto == null ? BigDecimal.ZERO : monto.setScale(2, java.math.RoundingMode.HALF_UP);
        if (m.signum() < 0 || m.compareTo(new BigDecimal("999.99")) > 0) {
            throw new IllegalArgumentException("El delivery debe estar entre S/ 0 y S/ 999.99.");
        }
        p.setCostoDelivery(m);
        recalcularTotal(p);
        publicar(p, false);
    }

    /** "Mesa A3" o "Llevar · Juan". La mesa debe venir cargada. */
    public static String etiqueta(Pedido p) {
        if (p.getTipo() == TipoPedido.LLEVAR) {
            return p.getCliente() != null ? "Llevar · " + p.getCliente() : "Para llevar #" + p.getId();
        }
        return p.getMesa() != null ? "Mesa " + p.getMesa().getCodigo() : "Pedido #" + p.getId();
    }

    // =====================================================
    //  Auxiliares
    // =====================================================

    private Pedido nuevoPedido(TipoPedido tipo, String username) {
        Usuario usuario = usuarioRepository.findByUsername(username)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado."));
        Pedido p = new Pedido();
        p.setTipo(tipo);
        p.setUsuario(usuario);
        p.setEstado(EstadoPedido.ABIERTO);
        p.setTotal(BigDecimal.ZERO);
        p.setCostoDelivery(BigDecimal.ZERO);
        return p;
    }

    private PedidoDetalle nuevaLinea(Pedido p, TipoLinea tipo, Producto producto,
                                     Integer cantidad, BigDecimal precio, String nota) {
        int cant = cantidad == null ? 1 : cantidad;
        if (cant < 1 || cant > CANTIDAD_MAXIMA) {
            throw new IllegalArgumentException("La cantidad debe estar entre 1 y " + CANTIDAD_MAXIMA + ".");
        }
        PedidoDetalle d = new PedidoDetalle();
        d.setPedido(p);
        d.setTipoLinea(tipo);
        d.setProducto(producto);
        d.setCantidad(cant);
        d.setPrecioUnitario(precio);
        d.setEstado(EstadoDetalle.PENDIENTE);
        String n = nota == null ? "" : nota.trim();
        d.setNota(n.isEmpty() ? null : recortar(n, 150));
        return d;
    }

    private Pedido pedidoAbierto(Integer pedidoId) {
        Pedido p = pedido(pedidoId);
        if (p.getEstado() != EstadoPedido.ABIERTO) {
            throw new IllegalArgumentException("El pedido ya está cerrado.");
        }
        return p;
    }

    private PedidoDetalle linea(Integer detalleId) {
        return detalleRepository.findById(detalleId)
                .orElseThrow(() -> new IllegalArgumentException("La línea no existe."));
    }

    /** Busca un producto activo y disponible hoy. Si se indica categoría, valida que sea de esa. */
    private Producto productoDisponible(Integer id, String categoria, String nombre) {
        if (id == null) {
            throw new IllegalArgumentException("Elige " + nombre + ".");
        }
        Producto p = productoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("El producto no existe."));
        if (categoria != null && !categoria.equals(p.getCategoria().getCodigo())) {
            throw new IllegalArgumentException("Elige " + nombre + " de la lista.");
        }
        if (!p.getActivo() || !p.getDisponible()) {
            throw new IllegalArgumentException(p.getNombre() + " no está disponible hoy.");
        }
        if (p.isAgotado()) {
            throw new IllegalArgumentException(p.getNombre() + " se agotó.");
        }
        return p;
    }

    /** Marca qué va para llevar (el plato y/o la entrada de un menú) y guarda los extras de la bolsa. */
    private void marcarParaLlevar(PedidoDetalle d, boolean plato, boolean entrada, List<String> extras) {
        d.setParaLlevar(plato);
        d.setEntradaLlevar(d.getEntrada() != null && entrada);
        if (!d.isAlgoParaLlevar() || extras == null || extras.isEmpty()) {
            d.setExtras(null);
            return;
        }
        String elegidos = EXTRAS_LLEVAR.stream()
                .filter(extras::contains)
                .collect(Collectors.joining(", "));
        d.setExtras(elegidos.isEmpty() ? null : elegidos);
    }

    // ---------- Cantidades (stock) ----------

    /**
     * Descuenta porciones. Si no alcanzan, lanza error y no se guarda nada del pedido.
     * Si el plato usa las porciones de otro (Filete al vapor -> Filete), descuenta de ese.
     */
    private void descontarProducto(Producto producto, int cantidad) {
        Producto fuente = producto.getFuenteStock();
        if (fuente.getStock() == null) {
            return;   // sin límite
        }
        if (productoRepository.descontarStock(fuente.getId(), cantidad) == 0) {
            Integer quedan = productoRepository.stockActual(fuente.getId());
            if (quedan == null) {
                return;   // el admin le quitó el límite mientras tanto
            }
            String mensaje = quedan <= 0
                    ? producto.getNombre() + " se agotó."
                    : "Solo quedan " + quedan + " de " + producto.getNombre() + ".";
            throw new IllegalArgumentException(mensaje);
        }
    }

    /** Descuenta presas del plato. Si no alcanzan, lanza error y no se guarda nada del pedido. */
    private void descontarPresa(Producto producto, Presa presa, int cantidad) {
        if (presa == null) {
            return;
        }
        Integer actual = productoPresaRepository.stockActual(producto.getId(), presa.getId());
        if (actual == null) {
            return;   // sin límite para esa presa
        }
        if (productoPresaRepository.descontar(producto.getId(), presa.getId(), cantidad) == 0) {
            Integer quedan = productoPresaRepository.stockActual(producto.getId(), presa.getId());
            if (quedan == null) {
                return;
            }
            String mensaje = quedan <= 0
                    ? "Ya no hay " + presa.getNombre().toLowerCase() + " para " + producto.getNombre() + "."
                    : "Solo quedan " + quedan + " de " + presa.getNombre().toLowerCase() + " para " + producto.getNombre() + ".";
            throw new IllegalArgumentException(mensaje);
        }
    }

    /** Descuenta la presa del plato y, si es doble, también la segunda. También la carne elegida. */
    private void descontarPresas(Producto producto, PedidoDetalle d, int cantidad) {
        descontarPresa(producto, d.getPresa(), cantidad);
        descontarPresa(producto, d.getPresa2(), cantidad);
        descontarCarne(d.getCarne(), cantidad);
        descontarCarne(d.getCarne2(), cantidad);
    }

    /** La carne elegida (tallarín con chuleta, chuleta adicional) descuenta del plato de esa carne. */
    private void descontarCarne(Carne carne, int cantidad) {
        if (carne == null || carne.getProducto() == null) {
            return;
        }
        Producto plato = carne.getProducto().getFuenteStock();
        Integer quedan = productoRepository.stockActual(plato.getId());
        if (quedan == null) {
            return;   // sin límite
        }
        if (productoRepository.descontarStock(plato.getId(), cantidad) == 0) {
            Integer ahora = productoRepository.stockActual(plato.getId());
            if (ahora == null) return;
            String c = carne.getNombre().toLowerCase();
            throw new IllegalArgumentException(ahora <= 0 ? "Ya no hay " + c + "." : "Solo quedan " + ahora + " de " + c + ".");
        }
    }

    private void devolverCarnes(PedidoDetalle d, int n) {
        if (d.getCarne() != null && d.getCarne().getProducto() != null)
            devolverPorciones(d.getCarne().getProducto(), n);
        if (d.getCarne2() != null && d.getCarne2().getProducto() != null)
            devolverPorciones(d.getCarne2().getProducto(), n);
    }

    /** Devuelve porciones al plato que las guarda (el mismo, o "Filete" si es Filete al vapor). */
    private void devolverPorciones(Producto producto, int n) {
        productoRepository.devolverStock(producto.getFuenteStock().getId(), n);
    }

    /** Devuelve lo descontado por una línea (cuando se quita antes de que la cocina la empiece). */
    private void devolverStock(PedidoDetalle d) {
        int cant = d.getCantidad();
        devolverPorciones(d.getProducto(), cant);
        if (d.getEntrada() != null) {
            devolverPorciones(d.getEntrada(), cant);
        }
        if (d.getPresa() != null) {
            productoPresaRepository.devolver(d.getProducto().getId(), d.getPresa().getId(), cant);
        }
        if (d.getPresa2() != null) {
            productoPresaRepository.devolver(d.getProducto().getId(), d.getPresa2().getId(), cant);
        }
        devolverCarnes(d, cant);
    }

    private Presa presaPara(Producto producto, Integer presaId) {
        if (!producto.getLlevaPresa()) {
            return null;
        }
        if (presaId == null) {
            throw new IllegalArgumentException("Elige la presa para " + producto.getNombre() + ".");
        }
        Presa presa = presaRepository.findById(presaId)
                .orElseThrow(() -> new IllegalArgumentException("La presa no existe."));
        if (!presa.getActivo()) {
            throw new IllegalArgumentException("Esa presa no está disponible.");
        }
        Integer quedan = productoPresaRepository.stockActual(producto.getId(), presaId);
        if (quedan != null && quedan <= 0) {
            throw new IllegalArgumentException("Ya no hay " + presa.getNombre().toLowerCase()
                    + " para " + producto.getNombre() + ". Elige otra presa.");
        }
        return presa;
    }

    private Carne carnePara(Producto producto, Integer carneId) {
        if (!producto.getLlevaCarne()) {
            return null;
        }
        if (carneId == null) {
            throw new IllegalArgumentException("Elige la carne para " + producto.getNombre() + ".");
        }
        Carne carne = catalogoService.carnesDisponibles().stream()
                .filter(c -> c.getId().equals(carneId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Esa carne no está disponible hoy."));
        sinAgotar(carne);
        return carne;
    }

    private void sinAgotar(Carne carne) {
        if (carne.getProducto() == null) return;
        Integer quedan = productoRepository.stockActual(carne.getProducto().getFuenteStock().getId());
        if (quedan != null && quedan <= 0) {
            throw new IllegalArgumentException("Ya no hay " + carne.getNombre().toLowerCase() + ". Elige otra carne.");
        }
    }

    /** La carne adicional (con extra): en tallarines con carne, o en una milanesa / filete / chuleta. */
    private Carne carneExtraPara(Producto producto, Integer carneId) {
        if (carneId == null) return null;
        if (producto.getLlevaCarne()) return carnePara(producto, carneId);
        if (!producto.isCarneAdicional()) return null;
        Carne extra = catalogoService.carnesDisponibles().stream()
                .filter(c -> c.getId().equals(carneId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Esa carne no está disponible hoy."));
        sinAgotar(extra);
        return extra;
    }

    private Acompanamiento acompanamiento(Integer id, TipoAcompanamiento tipo) {
        if (id == null) {
            return null;   // es opcional
        }
        Acompanamiento a = acompanamientoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("El acompañamiento no existe."));
        if (a.getTipo() != tipo || !a.getActivo() || !a.getDisponible()) {
            throw new IllegalArgumentException(a.getNombre() + " no está disponible hoy.");
        }
        return a;
    }

    private List<Acompanamiento> acompanamientosDisponibles(TipoAcompanamiento tipo) {
        return catalogoService.acompanamientos(tipo).stream().filter(Acompanamiento::getDisponible).toList();
    }

    private BigDecimal precioMenu(TipoPedido tipo) {
        return catalogoService.precioMenu(tipo == TipoPedido.LLEVAR
                ? CatalogoService.PRECIO_MENU_LLEVAR
                : CatalogoService.PRECIO_MENU_SALON);
    }

    private void liberarMesa(Pedido p) {
        if (p.getMesa() != null) {
            p.getMesa().setEstado(EstadoMesa.LIBRE);
        }
    }

    private void publicar(Pedido p, boolean nuevoParaCocina) {
        publicar(p.getId(), nuevoParaCocina);
    }

    private void publicar(Integer pedidoId, boolean nuevoParaCocina) {
        eventos.publishEvent(new CambioPedidoEvent(pedidoId, nuevoParaCocina));
    }

    private static int ordenZona(String zona) {
        int i = ORDEN_ZONAS.indexOf(zona);
        return i >= 0 ? i : ORDEN_ZONAS.size();
    }

    private static String recortar(String texto, int max) {
        return texto.length() <= max ? texto : texto.substring(0, max);
    }
}
