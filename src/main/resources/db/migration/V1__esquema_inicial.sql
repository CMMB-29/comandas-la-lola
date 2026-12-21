-- =====================================================
-- BD_REST_LOLA - Esquema completo (tablas + carta inicial)
-- Ubicación: src/main/resources/db/migration/V1__esquema_inicial.sql
--
-- Flyway lo ejecuta solo la primera vez que arranca la app con la base vacía.
-- IMPORTANTE: una vez que el sistema esté en uso real, NO se edita este archivo.
-- Cualquier cambio futuro va en un archivo nuevo: V2__..., V3__..., etc.
-- =====================================================

-- =====================================================
-- ESTRUCTURA DE TABLAS
-- stock = NULL -> sin límite · 0 -> agotado · N -> quedan N
-- =====================================================

-- Categorías de la carta (entradas, segundos, carta, adicionales, bebidas)
CREATE TABLE categoria (
    id           INT AUTO_INCREMENT PRIMARY KEY,
    codigo       VARCHAR(20) NOT NULL UNIQUE,
    nombre       VARCHAR(50) NOT NULL,
    orden        INT NOT NULL DEFAULT 0,
    va_a_cocina  BOOLEAN NOT NULL DEFAULT TRUE   -- bebidas y tápers no aparecen en el KDS
);

-- Productos que se venden
CREATE TABLE producto (
    id            INT AUTO_INCREMENT PRIMARY KEY,
    categoria_id  INT NOT NULL,
    nombre        VARCHAR(80) NOT NULL,
    precio        DECIMAL(8,2) NOT NULL,           -- precio si se pide suelto
    recargo_menu  DECIMAL(8,2) NOT NULL DEFAULT 0, -- extra si va dentro de un menú
    lleva_presa   BOOLEAN NOT NULL DEFAULT FALSE,  -- el mozo debe elegir la presa
    lleva_carne   BOOLEAN NOT NULL DEFAULT FALSE,  -- el mozo elige la carne (ej. tallarines verdes)
    disponible    BOOLEAN NOT NULL DEFAULT TRUE,   -- se activa/desactiva cada día
    stock         INT NULL,                        -- porciones que quedan hoy (NULL = sin límite)
    unidades_porcion INT NULL,                     -- unidades por porción (ej. tequeños = 4)
    activo        BOOLEAN NOT NULL DEFAULT TRUE,   -- FALSE = ya no se vende
    orden         INT NOT NULL DEFAULT 0,
    CONSTRAINT fk_producto_categoria FOREIGN KEY (categoria_id) REFERENCES categoria(id),
    CONSTRAINT uq_producto UNIQUE (categoria_id, nombre),
    CONSTRAINT ck_producto_precio CHECK (precio >= 0 AND recargo_menu >= 0),
    CONSTRAINT ck_producto_stock CHECK (stock IS NULL OR stock >= 0),
    CONSTRAINT ck_producto_unidades CHECK (unidades_porcion IS NULL OR unidades_porcion > 0)
);

-- Presas de pollo
CREATE TABLE presa (
    id      INT AUTO_INCREMENT PRIMARY KEY,
    nombre  VARCHAR(30) NOT NULL UNIQUE,
    activo  BOOLEAN NOT NULL DEFAULT TRUE
);

-- Cuántas presas de cada tipo quedan para cada plato de pollo
CREATE TABLE producto_presa (
    id           INT AUTO_INCREMENT PRIMARY KEY,
    producto_id  INT NOT NULL,
    presa_id     INT NOT NULL,
    stock        INT NULL,                       -- NULL = sin límite
    CONSTRAINT fk_pp_producto FOREIGN KEY (producto_id) REFERENCES producto(id),
    CONSTRAINT fk_pp_presa    FOREIGN KEY (presa_id)    REFERENCES presa(id),
    CONSTRAINT uq_producto_presa UNIQUE (producto_id, presa_id),
    CONSTRAINT ck_pp_stock CHECK (stock IS NULL OR stock >= 0)
);

-- Carnes a elegir en algunos segundos (filete, milanesa, chuleta...)
CREATE TABLE carne (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    nombre      VARCHAR(40) NOT NULL UNIQUE,
    disponible  BOOLEAN NOT NULL DEFAULT TRUE,
    activo      BOOLEAN NOT NULL DEFAULT TRUE
);

-- Menestras y guarniciones (acompañan a los segundos, sin costo)
CREATE TABLE acompanamiento (
    id          INT AUTO_INCREMENT PRIMARY KEY,
    tipo        VARCHAR(10) NOT NULL,
    nombre      VARCHAR(50) NOT NULL,
    disponible  BOOLEAN NOT NULL DEFAULT TRUE,
    activo      BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_acompanamiento UNIQUE (tipo, nombre),
    CONSTRAINT ck_acompanamiento_tipo CHECK (tipo IN ('MENESTRA', 'GUARNICION'))
);

-- Mesas del salón
CREATE TABLE mesa (
    id      INT AUTO_INCREMENT PRIMARY KEY,
    codigo  VARCHAR(5) NOT NULL UNIQUE,         -- lo que se ve: M1, A10, B9
    zona    VARCHAR(5) NOT NULL,                -- M, A, B
    numero  INT NOT NULL,                       -- para ordenar bien (A2 antes que A10)
    estado  VARCHAR(10) NOT NULL DEFAULT 'LIBRE',
    activo  BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT uq_mesa_zona_numero UNIQUE (zona, numero),
    CONSTRAINT ck_mesa_estado CHECK (estado IN ('LIBRE', 'OCUPADA'))
);

-- Usuarios del sistema
CREATE TABLE usuario (
    id             INT AUTO_INCREMENT PRIMARY KEY,
    nombre         VARCHAR(80) NOT NULL,
    username       VARCHAR(40) NOT NULL UNIQUE,
    password_hash  VARCHAR(100) NOT NULL,
    rol            VARCHAR(10) NOT NULL,
    activo         BOOLEAN NOT NULL DEFAULT TRUE,
    creado_en      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_usuario_rol CHECK (rol IN ('ADMIN', 'MOZO', 'COCINA', 'CAJA'))
);

-- Valores configurables desde el panel admin (precio del menú, etc.)
CREATE TABLE configuracion (
    clave        VARCHAR(50) PRIMARY KEY,
    valor        VARCHAR(100) NOT NULL,
    descripcion  VARCHAR(150)
);

-- Pedido (cabecera)
CREATE TABLE pedido (
    id           INT AUTO_INCREMENT PRIMARY KEY,
    tipo         VARCHAR(10) NOT NULL,                  -- SALON o LLEVAR
    mesa_id      INT NULL,                              -- vacío si es para llevar
    usuario_id   INT NOT NULL,                          -- mozo que tomó el pedido
    cliente      VARCHAR(80) NULL,                      -- nombre, útil para llevar
    estado       VARCHAR(10) NOT NULL DEFAULT 'ABIERTO',
    total        DECIMAL(10,2) NOT NULL DEFAULT 0,
    observacion  VARCHAR(255) NULL,
    creado_en    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cerrado_en   DATETIME NULL,
    CONSTRAINT fk_pedido_mesa    FOREIGN KEY (mesa_id)    REFERENCES mesa(id),
    CONSTRAINT fk_pedido_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id),
    CONSTRAINT ck_pedido_tipo    CHECK (tipo IN ('SALON', 'LLEVAR')),
    CONSTRAINT ck_pedido_estado  CHECK (estado IN ('ABIERTO', 'PAGADO', 'ANULADO'))
);

CREATE INDEX idx_pedido_estado    ON pedido (estado);
CREATE INDEX idx_pedido_creado_en ON pedido (creado_en);

-- Líneas del pedido
--   MENU   -> entrada_id = la entrada, producto_id = el segundo
--   SUELTO -> producto_id = el producto (entrada sola, segundo solo, carta, bebida...)
CREATE TABLE pedido_detalle (
    id               INT AUTO_INCREMENT PRIMARY KEY,
    pedido_id        INT NOT NULL,
    tipo_linea       VARCHAR(10) NOT NULL,
    producto_id      INT NOT NULL,
    entrada_id       INT NULL,
    presa_id         INT NULL,
    carne_id         INT NULL,
    menestra_id      INT NULL,
    guarnicion_id    INT NULL,
    cantidad         INT NOT NULL DEFAULT 1,
    precio_unitario  DECIMAL(8,2) NOT NULL,   -- precio cobrado en ese momento
    nota             VARCHAR(150) NULL,       -- "sin cebolla", "bien cocido"...
    estado           VARCHAR(15) NOT NULL DEFAULT 'PENDIENTE',
    creado_en        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_detalle_pedido     FOREIGN KEY (pedido_id)     REFERENCES pedido(id),
    CONSTRAINT fk_detalle_producto   FOREIGN KEY (producto_id)   REFERENCES producto(id),
    CONSTRAINT fk_detalle_entrada    FOREIGN KEY (entrada_id)    REFERENCES producto(id),
    CONSTRAINT fk_detalle_presa      FOREIGN KEY (presa_id)      REFERENCES presa(id),
    CONSTRAINT fk_detalle_carne      FOREIGN KEY (carne_id)      REFERENCES carne(id),
    CONSTRAINT fk_detalle_menestra   FOREIGN KEY (menestra_id)   REFERENCES acompanamiento(id),
    CONSTRAINT fk_detalle_guarnicion FOREIGN KEY (guarnicion_id) REFERENCES acompanamiento(id),
    CONSTRAINT ck_detalle_tipo       CHECK (tipo_linea IN ('MENU', 'SUELTO')),
    CONSTRAINT ck_detalle_cantidad   CHECK (cantidad > 0),
    CONSTRAINT ck_detalle_estado     CHECK (estado IN ('PENDIENTE', 'EN_PREPARACION', 'LISTO', 'ENTREGADO', 'ANULADO'))
);

CREATE INDEX idx_detalle_estado ON pedido_detalle (estado);

-- Pagos (un pedido puede pagarse en partes: mitad efectivo, mitad Yape)
CREATE TABLE pago (
    id         INT AUTO_INCREMENT PRIMARY KEY,
    pedido_id  INT NOT NULL,
    monto      DECIMAL(10,2) NOT NULL,
    metodo     VARCHAR(10) NOT NULL,
    creado_en  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_pago_pedido  FOREIGN KEY (pedido_id) REFERENCES pedido(id),
    CONSTRAINT ck_pago_monto   CHECK (monto > 0),
    CONSTRAINT ck_pago_metodo  CHECK (metodo IN ('EFECTIVO', 'YAPE', 'PLIN', 'TARJETA'))
);

-- =====================================================
-- DATOS INICIALES (carta)
-- =====================================================

-- ---------- Configuración ----------
INSERT INTO configuracion (clave, valor, descripcion) VALUES
('PRECIO_MENU_SALON',  '15.00', 'Menú completo (entrada + segundo) para comer en el local'),
('PRECIO_MENU_LLEVAR', '16.00', 'Menú completo (entrada + segundo) para llevar');

-- ---------- Categorías ----------
INSERT INTO categoria (codigo, nombre, orden, va_a_cocina) VALUES
('ENTRADA',   'Entradas',        1, TRUE),
('SEGUNDO',   'Segundos',        2, TRUE),
('CARTA',     'Platos a la carta', 3, TRUE),
('ADICIONAL', 'Adicionales',     4, TRUE),
('BEBIDA',    'Bebidas',         5, FALSE);

SET @entrada   = (SELECT id FROM categoria WHERE codigo = 'ENTRADA');
SET @segundo   = (SELECT id FROM categoria WHERE codigo = 'SEGUNDO');
SET @carta     = (SELECT id FROM categoria WHERE codigo = 'CARTA');
SET @adicional = (SELECT id FROM categoria WHERE codigo = 'ADICIONAL');
SET @bebida    = (SELECT id FROM categoria WHERE codigo = 'BEBIDA');

-- ---------- Entradas (sueltas S/5, ceviche S/10) ----------
INSERT INTO producto (categoria_id, nombre, precio, lleva_presa, orden) VALUES
(@entrada, 'Sopa de la casa',      5.00, FALSE, 1),
(@entrada, 'Aguadito',             5.00, FALSE, 2),
(@entrada, 'Sopa a la minuta',     5.00, FALSE, 3),
(@entrada, 'Ensalada de palta',    5.00, FALSE, 4),
(@entrada, 'Tequeños',             5.00, FALSE, 5),
(@entrada, 'Papa rellena',         5.00, FALSE, 6),
(@entrada, 'Papa a la huancaína',  5.00, FALSE, 7),
(@entrada, 'Ceviche',             10.00, FALSE, 8);

-- ---------- Segundos (solos S/12) ----------
INSERT INTO producto (categoria_id, nombre, precio, lleva_presa, orden) VALUES
(@segundo, 'Tallarines verdes',            12.00, FALSE,  1),
(@segundo, 'Milanesa',                     12.00, FALSE,  2),
(@segundo, 'Filete',                       12.00, FALSE,  3),
(@segundo, 'Chuleta',                      12.00, FALSE,  4),
(@segundo, 'Ají de gallina',               12.00, FALSE,  5),
(@segundo, 'Escabeche de pollo',           12.00, TRUE,   6),
(@segundo, 'Escabeche de pescado',         12.00, FALSE,  7),
(@segundo, 'Pescado frito',                12.00, FALSE,  8),
(@segundo, 'Hígado frito',                 12.00, FALSE,  9),
(@segundo, 'Filete al vapor',              12.00, FALSE, 10),
(@segundo, 'Patita con maní',              12.00, FALSE, 11),
(@segundo, 'Mondonguito a la italiana',    12.00, FALSE, 12),
(@segundo, 'Cau cau',                      12.00, FALSE, 13),
(@segundo, 'Pollo al horno',               12.00, TRUE,  14),
(@segundo, 'Pollo a la olla',              12.00, TRUE,  15),
(@segundo, 'Olluquito',                    12.00, FALSE, 16),
(@segundo, 'Arroz con pollo',              12.00, TRUE,  17),
(@segundo, 'Locro de zapallo',             12.00, FALSE, 18),
(@segundo, 'Seco de pollo',                12.00, TRUE,  19),
(@segundo, 'Tallarines rojos',             12.00, FALSE, 20),
(@segundo, 'Pollada',                      12.00, TRUE,  21);

-- ---------- Platos a la carta ----------
INSERT INTO producto (categoria_id, nombre, precio, lleva_presa, orden) VALUES
(@carta, 'Lomo saltado',                      20.00, FALSE, 1),
(@carta, 'Pollo saltado',                     20.00, FALSE, 2),
(@carta, 'Tallarín saltado de pollo',         20.00, FALSE, 3),
(@carta, 'Tallarín saltado de carne',         20.00, FALSE, 4),
(@carta, 'Tallarín verde con churrasco',      20.00, FALSE, 5),
(@carta, 'Churrasco con papas fritas',        20.00, FALSE, 6),
(@carta, 'Tacu tacu con lomo saltado',        25.00, FALSE, 7);

-- ---------- Adicionales ----------
INSERT INTO producto (categoria_id, nombre, precio, lleva_presa, orden) VALUES
(@adicional, 'Huevo frito',                2.00, FALSE, 1),
(@adicional, 'Porción de arroz',           5.00, FALSE, 2),
(@adicional, 'Porción de papas fritas',    5.00, FALSE, 3),
(@adicional, 'Presa adicional',            6.00, TRUE,  4),
(@adicional, 'Táper pequeño',              0.50, FALSE, 5),
(@adicional, 'Táper grande',               1.00, FALSE, 6);

-- ---------- Bebidas ----------
INSERT INTO producto (categoria_id, nombre, precio, lleva_presa, orden) VALUES
(@bebida, 'Coca-Cola 296 ml',        2.50, FALSE,  1),
(@bebida, 'Inca Kola 296 ml',        2.50, FALSE,  2),
(@bebida, 'Coca-Cola 600 ml',        4.00, FALSE,  3),
(@bebida, 'Coca-Cola Zero 600 ml',   4.00, FALSE,  4),
(@bebida, 'Inca Kola 600 ml',        4.00, FALSE,  5),
(@bebida, 'Inca Kola Zero 600 ml',   4.00, FALSE,  6),
(@bebida, 'Gordita 625 ml',          5.00, FALSE,  7),
(@bebida, 'Coca-Cola 1 L',           7.00, FALSE,  8),
(@bebida, 'Inca Kola 1 L',           7.00, FALSE,  9),
(@bebida, 'Coca-Cola 1.5 L',        10.00, FALSE, 10),
(@bebida, 'Inca Kola 1.5 L',        10.00, FALSE, 11),
(@bebida, 'Agua 750 ml',             3.00, FALSE, 12),
(@bebida, 'Chicha 1/2 L',            5.00, FALSE, 13),
(@bebida, 'Chicha 1 L',             10.00, FALSE, 14),
(@bebida, 'Refresco en botella',     1.50, FALSE, 15);

-- ---------- Menestras y guarniciones ----------
INSERT INTO acompanamiento (tipo, nombre) VALUES
('MENESTRA',   'Alverjita verde'),
('MENESTRA',   'Frejoles'),
('MENESTRA',   'Pallares'),
('MENESTRA',   'Lentejas'),
('MENESTRA',   'Garbanzo'),
('GUARNICION', 'Papa sancochada'),
('GUARNICION', 'Camote'),
('GUARNICION', 'Papas fritas'),
('GUARNICION', 'Ensalada rusa'),
('GUARNICION', 'Puré'),
('GUARNICION', 'Huancaína');

-- ---------- Presas (ajustar a las que realmente sirven) ----------
INSERT INTO presa (nombre) VALUES
('Pierna'), ('Pecho'), ('Encuentro'), ('Ala');

-- ---------- Mesas: M1-M6, A1-A10, B1-B9 (25 en total) ----------
INSERT INTO mesa (codigo, zona, numero) VALUES
('M1', 'M', 1), ('M2', 'M', 2), ('M3', 'M', 3),
('M4', 'M', 4), ('M5', 'M', 5), ('M6', 'M', 6),

('A1', 'A', 1), ('A2', 'A', 2), ('A3', 'A', 3), ('A4', 'A', 4), ('A5', 'A', 5),
('A6', 'A', 6), ('A7', 'A', 7), ('A8', 'A', 8), ('A9', 'A', 9), ('A10', 'A', 10),

('B1', 'B', 1), ('B2', 'B', 2), ('B3', 'B', 3), ('B4', 'B', 4), ('B5', 'B', 5),
('B6', 'B', 6), ('B7', 'B', 7), ('B8', 'B', 8), ('B9', 'B', 9);

-- ---------- Carnes a elegir ----------
INSERT INTO carne (nombre) VALUES
('Filete'), ('Milanesa'), ('Chuleta'), ('Pollo'), ('Hígado');

-- Segundos que se sirven con carne a elegir
UPDATE producto p
JOIN categoria c ON c.id = p.categoria_id
SET p.lleva_carne = TRUE
WHERE c.codigo = 'SEGUNDO'
  AND p.nombre IN ('Tallarines verdes', 'Tallarines rojos');

-- ---------- Unidades por porción ----------
UPDATE producto SET unidades_porcion = 4 WHERE nombre = 'Tequeños';

-- ---------- Presas por plato (una fila por plato con presa y tipo de presa) ----------
INSERT INTO producto_presa (producto_id, presa_id)
SELECT p.id, pr.id
FROM producto p
CROSS JOIN presa pr
WHERE p.lleva_presa = TRUE;
