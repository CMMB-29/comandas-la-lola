-- =====================================================
-- BD_REST_LOLA - V3: Gastos del día y cierre de caja
-- Ubicación: src/main/resources/db/migration/V3__cierre_caja.sql
-- =====================================================

-- Gastos pagados con dinero de la caja (gas, insumos, movilidad...)
CREATE TABLE gasto (
    id           INT AUTO_INCREMENT PRIMARY KEY,
    fecha        DATE NOT NULL,
    descripcion  VARCHAR(120) NOT NULL,
    monto        DECIMAL(10,2) NOT NULL,
    usuario_id   INT NOT NULL,
    creado_en    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_gasto_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id),
    CONSTRAINT ck_gasto_monto CHECK (monto > 0)
);

CREATE INDEX idx_gasto_fecha ON gasto (fecha);

-- Un cierre por día: lo que debería haber en efectivo vs. lo que se contó
CREATE TABLE cierre_caja (
    id               INT AUTO_INCREMENT PRIMARY KEY,
    fecha            DATE NOT NULL UNIQUE,
    fondo_inicial    DECIMAL(10,2) NOT NULL DEFAULT 0,   -- sencillo con que se abrió la caja
    ventas_efectivo  DECIMAL(10,2) NOT NULL DEFAULT 0,
    ventas_digitales DECIMAL(10,2) NOT NULL DEFAULT 0,   -- Yape, Plin y tarjeta
    gastos           DECIMAL(10,2) NOT NULL DEFAULT 0,
    esperado         DECIMAL(10,2) NOT NULL,             -- fondo + efectivo - gastos
    contado          DECIMAL(10,2) NOT NULL,
    diferencia       DECIMAL(10,2) NOT NULL,             -- contado - esperado
    observacion      VARCHAR(255) NULL,
    usuario_id       INT NOT NULL,
    cerrado_en       DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_cierre_usuario FOREIGN KEY (usuario_id) REFERENCES usuario(id),
    CONSTRAINT ck_cierre_montos CHECK (fondo_inicial >= 0 AND contado >= 0)
);
