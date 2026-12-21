package com.restlola.comandas.catalogo;

import com.restlola.comandas.config.Configuracion;
import com.restlola.comandas.config.ConfiguracionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Transactional
public class CatalogoService {

    public static final String PRECIO_MENU_SALON = "PRECIO_MENU_SALON";
    public static final String PRECIO_MENU_LLEVAR = "PRECIO_MENU_LLEVAR";
    /** Lo que se cobra por la segunda presa o carne (presa doble). */
    public static final String PRECIO_PRESA_EXTRA = "PRECIO_PRESA_EXTRA";
    /** Carta pública: número de WhatsApp que recibe los pedidos y si la carta está activa. */
    public static final String WHATSAPP_PEDIDOS = "WHATSAPP_PEDIDOS";
    public static final String CARTA_PUBLICA = "CARTA_PUBLICA";
    public static final String PRECIO_DELIVERY = "PRECIO_DELIVERY";

    /** Categorías que cambian cada día (se reinician con "Nuevo día"). */
    private static final Set<String> CATEGORIAS_DEL_DIA = Set.of("ENTRADA", "SEGUNDO");

    private static final BigDecimal PRECIO_MAXIMO = new BigDecimal("9999.99");

    private final ProductoRepository productoRepository;
    private final AcompanamientoRepository acompanamientoRepository;
    private final ConfiguracionRepository configuracionRepository;
    private final CarneRepository carneRepository;
    private final PresaRepository presaRepository;
    private final ProductoPresaRepository productoPresaRepository;
    private final CategoriaRepository categoriaRepository;

    private static final int CANTIDAD_MAXIMA_STOCK = 9999;

    // ---------- Consultas ----------

    @Transactional(readOnly = true)
    public List<SeccionCarta> seccionesCarta() {
        Map<String, SeccionCarta> secciones = new LinkedHashMap<>();
        for (Producto p : productoRepository.findActivosConCategoria()) {
            Categoria c = p.getCategoria();
            secciones.computeIfAbsent(c.getCodigo(),
                    k -> new SeccionCarta(c.getCodigo(), c.getNombre(), new ArrayList<>()))
                    .getProductos().add(p);
        }
        return new ArrayList<>(secciones.values());
    }

    @Transactional(readOnly = true)
    public List<Acompanamiento> acompanamientos(TipoAcompanamiento tipo) {
        return acompanamientoRepository.findByTipoAndActivoTrueOrderByNombreAsc(tipo);
    }

    /** Presas que quedan por plato: id del plato -> filas (una por tipo de presa). */
    @Transactional(readOnly = true)
    public Map<Integer, List<ProductoPresa>> presasPorProducto() {
        Map<Integer, List<ProductoPresa>> mapa = new LinkedHashMap<>();
        for (ProductoPresa pp : productoPresaRepository.findTodasConPresa()) {
            mapa.computeIfAbsent(pp.getProducto().getId(), k -> new ArrayList<>()).add(pp);
        }
        return mapa;
    }

    /**
     * Para el mozo: por cada plato con presa, un texto JSON con lo que queda de cada presa.
     * Ej. {"1":6,"2":0,"3":null} -> pierna 6, pecho agotado, encuentro sin límite.
     */
    @Transactional(readOnly = true)
    public Map<Integer, String> presasJson() {
        Map<Integer, String> json = new LinkedHashMap<>();
        presasPorProducto().forEach((productoId, filas) -> {
            StringBuilder sb = new StringBuilder("{");
            for (int i = 0; i < filas.size(); i++) {
                ProductoPresa pp = filas.get(i);
                if (i > 0) sb.append(',');
                sb.append('"').append(pp.getPresa().getId()).append("\":")
                  .append(pp.getStock() == null ? "null" : pp.getStock());
            }
            json.put(productoId, sb.append('}').toString());
        });
        return json;
    }

    /** Todas las carnes (para el admin). */
    @Transactional(readOnly = true)
    public List<Carne> carnes() {
        return carneRepository.findByActivoTrueOrderByIdAsc();
    }

    /** Solo las carnes que hay hoy (para el mozo). */
    @Transactional(readOnly = true)
    public List<Carne> carnesDisponibles() {
        return carneRepository.findByDisponibleTrueAndActivoTrueOrderByIdAsc();
    }

    @Transactional(readOnly = true)
    public BigDecimal precioMenu(String clave) {
        return configuracionRepository.findById(clave)
                .map(c -> new BigDecimal(c.getValor()))
                .orElse(BigDecimal.ZERO);
    }

    @Transactional(readOnly = true)
    public long productosDisponibles() {
        return productoRepository.countByDisponibleTrueAndActivoTrue();
    }

    // ---------- Cambios ----------

    /** Cambia "hay / no hay" de un producto. Devuelve el código de su categoría. */
    public String cambiarDisponible(Integer productoId) {
        Producto p = buscarProducto(productoId);
        p.setDisponible(!p.getDisponible());
        return p.getCategoria().getCodigo();
    }

    /** Cambia el precio suelto de un producto. Devuelve el código de su categoría. */
    public String cambiarPrecio(Integer productoId, BigDecimal precio) {
        Producto p = buscarProducto(productoId);
        p.setPrecio(validarPrecio(precio));
        return p.getCategoria().getCodigo();
    }

    /** Lo que se suma al precio del menú si se elige este plato (ej. ceviche +5 = menú de S/ 20). */
    public String cambiarRecargo(Integer productoId, BigDecimal recargo) {
        Producto p = buscarProducto(productoId);
        if (!CATEGORIAS_DEL_DIA.contains(p.getCategoria().getCodigo())) {
            throw new IllegalArgumentException(p.getNombre() + " no va en el menú.");
        }
        p.setRecargoMenu(recargo == null ? BigDecimal.ZERO : validarPrecio(recargo));
        return p.getCategoria().getCodigo();
    }

    /** Agrega un plato o bebida nueva a la carta. Queda disponible hoy. Devuelve el código de su categoría. */
    public String agregarProducto(String categoriaCodigo, String nombre, BigDecimal precio, boolean llevaPresa) {
        Categoria c = categoriaRepository.findByCodigo(categoriaCodigo == null ? "" : categoriaCodigo)
                .orElseThrow(() -> new IllegalArgumentException("Elige la categoría."));
        String n = nombre == null ? "" : nombre.trim().replaceAll("\\s+", " ");
        if (n.isEmpty() || n.length() > 80) {
            throw new IllegalArgumentException("Escribe el nombre del plato (máximo 80 letras).");
        }
        n = n.substring(0, 1).toUpperCase() + n.substring(1);
        if (productoRepository.existsByCategoriaIdAndNombreIgnoreCase(c.getId(), n)) {
            throw new IllegalArgumentException("\"" + n + "\" ya está en " + c.getNombre() + ".");
        }
        Producto p = new Producto();
        p.setCategoria(c);
        p.setNombre(n);
        p.setPrecio(validarPrecio(precio));
        p.setRecargoMenu(BigDecimal.ZERO);
        p.setLlevaPresa(llevaPresa);
        p.setLlevaCarne(false);
        p.setLlevaAcompanamiento(false);
        p.setDisponible(true);
        p.setActivo(true);
        p.setOrden(productoRepository.maxOrden(c.getId()) + 1);
        if (CON_ELECCION.contains(c.getCodigo()) && !llevaPresa) {
            p.setStockDe(platoDeCarneEnNombre(n));   // "Filete al vapor" usa las porciones de "Filete"
        }
        productoRepository.save(p);
        if (llevaPresa) {
            // Todas las presas, sin límite (el admin pone cuántas hay en "Presas de este plato")
            for (Presa presa : presaRepository.findByActivoTrueOrderByIdAsc()) {
                productoPresaRepository.save(new ProductoPresa(null, p, presa, null));
            }
        }
        return c.getCodigo();
    }

    /**
     * Cuántas porciones quedan. null = sin límite. Devuelve el código de su categoría.
     * Si el plato usa las porciones de otro (Filete al vapor), cambia las de ese (Filete).
     */
    public String cambiarStock(Integer productoId, Integer stock) {
        Producto p = buscarProducto(productoId);
        p.getFuenteStock().setStock(validarCantidad(stock, "La cantidad"));
        if (stock != null && stock > 0 && !p.getDisponible()) {
            p.setDisponible(true);   // si le pone cantidad, es porque hay
        }
        return p.getCategoria().getCodigo();
    }

    /** Unidades por porción (ej. tequeños = 4). null = no aplica. */
    public String cambiarUnidades(Integer productoId, Integer unidades) {
        Producto p = buscarProducto(productoId);
        if (unidades != null && (unidades < 1 || unidades > 99)) {
            throw new IllegalArgumentException("Las unidades por porción deben estar entre 1 y 99.");
        }
        p.setUnidadesPorcion(unidades);
        return p.getCategoria().getCodigo();
    }

    /** Guarda cuántas presas de cada tipo quedan para un plato. null = sin límite. */
    public String cambiarPresas(Integer productoId, Map<Integer, Integer> stockPorPresa) {
        Producto p = buscarProducto(productoId);
        if (!p.getLlevaPresa()) {
            throw new IllegalArgumentException(p.getNombre() + " no lleva presa.");
        }
        for (Map.Entry<Integer, Integer> e : stockPorPresa.entrySet()) {
            Integer stock = validarCantidad(e.getValue(), "La cantidad de presas");
            ProductoPresa pp = productoPresaRepository.buscar(productoId, e.getKey())
                    .orElseGet(() -> {
                        Presa presa = presaRepository.findById(e.getKey())
                                .orElseThrow(() -> new IllegalArgumentException("La presa no existe."));
                        return new ProductoPresa(null, p, presa, null);
                    });
            pp.setStock(stock);
            productoPresaRepository.save(pp);
        }
        return p.getCategoria().getCodigo();
    }

    public void cambiarDisponibleAcompanamiento(Integer id) {
        Acompanamiento a = acompanamientoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("El acompañamiento no existe."));
        a.setDisponible(!a.getDisponible());
    }

    /** Platos donde se puede pedir que el mozo elija presa o carne: segundos y platos a la carta. */
    private static final java.util.Set<String> CON_ELECCION = java.util.Set.of("SEGUNDO", "CARTA");

    /** Muestra u oculta el producto en la carta pública (pedidos por el link). Devuelve el código de su categoría. */
    public String cambiarEnCartaPublica(Integer productoId) {
        Producto p = buscarProducto(productoId);
        p.setEnCartaPublica(!Boolean.TRUE.equals(p.getEnCartaPublica()));
        return p.getCategoria().getCodigo();
    }

    /** Activa o desactiva "carne a elegir" (tallarines verdes, tallarín saltado...). Devuelve el código de su categoría. */
    public String cambiarLlevaCarne(Integer productoId) {
        Producto p = buscarProducto(productoId);
        if (!CON_ELECCION.contains(p.getCategoria().getCodigo())) {
            throw new IllegalArgumentException(p.getNombre() + ": la carne solo se elige en segundos y platos a la carta.");
        }
        p.setLlevaCarne(!p.getLlevaCarne());
        return p.getCategoria().getCodigo();
    }

    /** Activa o desactiva "menestra y guarnición a elegir" (solo segundos: milanesa, filete, chuleta...). */
    public String cambiarLlevaAcompanamiento(Integer productoId) {
        Producto p = buscarProducto(productoId);
        if (!"SEGUNDO".equals(p.getCategoria().getCodigo())) {
            throw new IllegalArgumentException(p.getNombre() + ": la menestra y la guarnición solo se eligen en los segundos.");
        }
        p.setLlevaAcompanamiento(!Boolean.TRUE.equals(p.getLlevaAcompanamiento()));
        return p.getCategoria().getCodigo();
    }

    /**
     * Activa o desactiva "presa a elegir" (pollo al horno, arroz con pollo...): el mozo elige la presa de cada plato.
     * Al activarla, el plato queda con todas las presas sin límite (se cambian en "Presas de este plato").
     */
    public String cambiarLlevaPresa(Integer productoId) {
        Producto p = buscarProducto(productoId);
        if (!CON_ELECCION.contains(p.getCategoria().getCodigo())) {
            throw new IllegalArgumentException(p.getNombre() + ": la presa solo se elige en segundos y platos a la carta.");
        }
        p.setLlevaPresa(!p.getLlevaPresa());
        if (p.getLlevaPresa()) {
            java.util.Set<Integer> yaTiene = new java.util.HashSet<>();
            for (ProductoPresa pp : productoPresaRepository.findTodasConPresa()) {
                if (pp.getProducto().getId().equals(p.getId())) yaTiene.add(pp.getPresa().getId());
            }
            for (Presa presa : presaRepository.findByActivoTrueOrderByIdAsc()) {
                if (!yaTiene.contains(presa.getId())) {
                    productoPresaRepository.save(new ProductoPresa(null, p, presa, null));
                }
            }
        }
        return p.getCategoria().getCodigo();
    }

    public void cambiarDisponibleCarne(Integer id) {
        Carne c = carneRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("La carne no existe."));
        c.setDisponible(!c.getDisponible());
    }

    public void agregarCarne(String nombre) {
        String n = nombre == null ? "" : nombre.trim();
        if (n.isEmpty() || n.length() > 40) {
            throw new IllegalArgumentException("Escribe el nombre de la carne (máximo 40 letras).");
        }
        n = n.substring(0, 1).toUpperCase() + n.substring(1);
        if (carneRepository.existsByNombreIgnoreCase(n)) {
            throw new IllegalArgumentException("La carne \"" + n + "\" ya existe.");
        }
        Carne c = new Carne(null, n, true, true);
        c.setProducto(platoDeCarne(n));
        carneRepository.save(c);
    }

    /** El segundo con el nombre de la carne ("Chuleta") o "<carne> frito" ("Hígado frito"). */
    private Producto platoDeCarne(String carne) {
        String c = sinTildes(carne);
        List<Producto> segundos = productoRepository.findActivosConCategoria().stream()
                .filter(p -> "SEGUNDO".equals(p.getCategoria().getCodigo()))
                .toList();
        for (String nombre : List.of(c, c + " frito", c + " frita")) {
            for (Producto p : segundos) {
                if (sinTildes(p.getNombre()).equals(nombre)) return p;
            }
        }
        return null;
    }

    private static String sinTildes(String s) {
        return java.text.Normalizer.normalize(s == null ? "" : s.trim(), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase();
    }

    /** Elige de qué plato descuenta la carne (null = sin límite). */
    public void cambiarPlatoDeCarne(Integer carneId, Integer productoId) {
        Carne c = carneRepository.findById(carneId)
                .orElseThrow(() -> new IllegalArgumentException("La carne no existe."));
        if (productoId == null) {
            c.setProducto(null);
            return;
        }
        Producto p = productoRepository.findById(productoId)
                .orElseThrow(() -> new IllegalArgumentException("El plato no existe."));
        if (!"SEGUNDO".equals(p.getCategoria().getCodigo())) {
            throw new IllegalArgumentException("La carne solo puede descontar de un segundo.");
        }
        c.setProducto(p);
    }

    /**
     * El plato de la carne con la que empieza el nombre: "Filete al vapor" -> "Filete",
     * "Pescado al vapor" -> "Pescado frito". Null si no empieza con ninguna carne.
     */
    private Producto platoDeCarneEnNombre(String nombrePlato) {
        String n = sinTildes(nombrePlato);
        for (Carne c : carneRepository.findAll()) {
            if (c.getProducto() != null && n.startsWith(sinTildes(c.getNombre()) + " ")
                    && c.getProducto().getStockDe() == null) {
                return c.getProducto();
            }
        }
        return null;
    }

    /**
     * Elige de qué plato usa las porciones (Filete al vapor -> Filete). null = las suyas.
     * Devuelve el código de su categoría.
     */
    public String cambiarStockDe(Integer productoId, Integer fuenteId) {
        Producto p = buscarProducto(productoId);
        if (fuenteId == null) {
            p.setStockDe(null);
            return p.getCategoria().getCodigo();
        }
        Producto fuente = buscarProducto(fuenteId);
        if (fuente.getId().equals(p.getId())) {
            p.setStockDe(null);
            return p.getCategoria().getCodigo();
        }
        if (!"SEGUNDO".equals(fuente.getCategoria().getCodigo())) {
            throw new IllegalArgumentException("Solo se pueden usar las porciones de un segundo.");
        }
        if (fuente.getStockDe() != null) {
            throw new IllegalArgumentException(fuente.getNombre() + " ya usa las porciones de "
                    + fuente.getStockDe().getNombre() + ". Elige " + fuente.getStockDe().getNombre() + ".");
        }
        if (productoRepository.existsByStockDeId(p.getId())) {
            throw new IllegalArgumentException("Otros platos usan las porciones de " + p.getNombre()
                    + ", así que debe guardar las suyas.");
        }
        p.setStockDe(fuente);
        return p.getCategoria().getCodigo();
    }

    /** Segundos activos, para unir cada carne con su plato. */
    @Transactional(readOnly = true)
    public List<Producto> segundosActivos() {
        return productoRepository.findActivosConCategoria().stream()
                .filter(p -> "SEGUNDO".equals(p.getCategoria().getCodigo()))
                .toList();
    }

    public void cambiarPreciosMenu(BigDecimal salon, BigDecimal llevar, BigDecimal extraDoble) {
        guardarConfig(PRECIO_MENU_SALON, validarPrecio(salon));
        guardarConfig(PRECIO_MENU_LLEVAR, validarPrecio(llevar));
        if (extraDoble != null) {
            guardarConfig(PRECIO_PRESA_EXTRA, extraDoble.signum() == 0 ? BigDecimal.ZERO.setScale(2) : validarPrecio(extraDoble));
        }
    }

    /**
     * Nuevo día: entradas y segundos pasan a "no hay" y sin cantidades,
     * y las presas de todos los platos vuelven a "sin límite".
     */
    public void reiniciarMenuDelDia() {
        for (Producto p : productoRepository.findActivosConCategoria()) {
            if (CATEGORIAS_DEL_DIA.contains(p.getCategoria().getCodigo())) {
                p.setDisponible(false);
                p.setStock(null);
            }
        }
        productoPresaRepository.limpiarTodo();
    }

    // ---------- Auxiliares ----------

    private Producto buscarProducto(Integer id) {
        return productoRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("El producto no existe."));
    }

    private Integer validarCantidad(Integer cantidad, String que) {
        if (cantidad != null && (cantidad < 0 || cantidad > CANTIDAD_MAXIMA_STOCK)) {
            throw new IllegalArgumentException(que + " debe estar entre 0 y " + CANTIDAD_MAXIMA_STOCK + ".");
        }
        return cantidad;
    }

    private BigDecimal validarPrecio(BigDecimal precio) {
        if (precio == null || precio.signum() < 0 || precio.compareTo(PRECIO_MAXIMO) > 0) {
            throw new IllegalArgumentException("El precio debe estar entre 0 y " + PRECIO_MAXIMO + ".");
        }
        return precio.setScale(2, RoundingMode.HALF_UP);
    }

    // ---------- Carta pública (pedidos por WhatsApp) ----------

    @Transactional(readOnly = true)
    public String whatsappPedidos() {
        return configuracionRepository.findById(WHATSAPP_PEDIDOS).map(Configuracion::getValor).orElse("");
    }

    @Transactional(readOnly = true)
    public boolean cartaPublicaActiva() {
        return configuracionRepository.findById(CARTA_PUBLICA).map(c -> "true".equals(c.getValor())).orElse(false);
    }

    /**
     * Guarda el número de WhatsApp: solo dígitos, con código de país.
     * Un celular de Perú de 9 dígitos (987654321) se guarda como 51987654321. Vacío = sin número.
     */
    public String cambiarWhatsappPedidos(String numero) {
        String digitos = numero == null ? "" : numero.replaceAll("[^0-9]", "");
        if (digitos.length() == 9 && digitos.startsWith("9")) {
            digitos = "51" + digitos;
        }
        if (!digitos.isEmpty() && (digitos.length() < 10 || digitos.length() > 15)) {
            throw new IllegalArgumentException("Escribe el número completo, por ejemplo 987 654 321 o +51 987 654 321.");
        }
        guardarTexto(WHATSAPP_PEDIDOS, digitos, "Número de WhatsApp que recibe los pedidos de la carta pública");
        if (digitos.isEmpty()) {
            guardarTexto(CARTA_PUBLICA, "false", "Carta pública activa (true/false)");
        }
        return digitos;
    }

    /** Costo del delivery que se suma en la carta pública. */
    public void cambiarPrecioDelivery(BigDecimal precio) {
        guardarConfig(PRECIO_DELIVERY, validarPrecio(precio));
    }

    /** Activa o apaga la carta pública. Para activarla debe haber un número de WhatsApp. */
    public boolean cambiarCartaPublica() {
        boolean activar = !cartaPublicaActiva();
        if (activar && whatsappPedidos().isEmpty()) {
            throw new IllegalArgumentException("Primero guarda el número de WhatsApp que recibirá los pedidos.");
        }
        guardarTexto(CARTA_PUBLICA, String.valueOf(activar), "Carta pública activa (true/false)");
        return activar;
    }

    private void guardarTexto(String clave, String valor, String descripcion) {
        Configuracion c = configuracionRepository.findById(clave)
                .orElseGet(() -> new Configuracion(clave, null, descripcion));
        c.setValor(valor);
        configuracionRepository.save(c);
    }

    private void guardarConfig(String clave, BigDecimal valor) {
        Configuracion c = configuracionRepository.findById(clave)
                .orElseGet(() -> new Configuracion(clave, null, null));
        c.setValor(valor.toPlainString());
        configuracionRepository.save(c);
    }
}
