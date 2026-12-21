-- =====================================================
-- V11: Pedidos de la carta pública que llegan DIRECTO al sistema
--   El cliente pide desde /carta; queda "por confirmar" hasta que el mozo lo acepta
--   (ahí recién se crea el pedido para llevar y va a cocina) o lo rechaza.
--   Solo agrega una tabla: no toca pedidos ni ventas.
-- =====================================================

CREATE TABLE pedido_web (
    id           INT AUTO_INCREMENT PRIMARY KEY,
    codigo       VARCHAR(8)    NOT NULL,                  -- para que el cliente vea cómo va su pedido
    cliente      VARCHAR(60)   NOT NULL,
    telefono     VARCHAR(15)   NOT NULL,
    entrega      VARCHAR(10)   NOT NULL,                  -- RECOJO o DELIVERY
    direccion    VARCHAR(150)  NULL,
    hora         VARCHAR(30)   NULL,
    nota         VARCHAR(150)  NULL,
    detalle      TEXT          NOT NULL,                  -- lo pedido (ids), una línea por plato
    resumen      TEXT          NOT NULL,                  -- lo pedido escrito, para mostrar
    total        DECIMAL(10,2) NOT NULL,                  -- incluye el delivery
    delivery     DECIMAL(8,2)  NOT NULL DEFAULT 0,
    estado       VARCHAR(10)   NOT NULL DEFAULT 'PENDIENTE',
    motivo       VARCHAR(150)  NULL,                      -- por qué se rechazó
    pedido_id    INT           NULL,                      -- el pedido que se creó al aceptarlo
    ip           VARCHAR(45)   NULL,
    creado_en    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    atendido_en  DATETIME      NULL,
    atendido_por VARCHAR(50)   NULL,
    CONSTRAINT uq_pedido_web_codigo UNIQUE (codigo),
    CONSTRAINT fk_pedido_web_pedido FOREIGN KEY (pedido_id) REFERENCES pedido(id),
    CONSTRAINT ck_pedido_web_estado CHECK (estado IN ('PENDIENTE', 'ACEPTADO', 'RECHAZADO'))
);

CREATE INDEX idx_pedido_web_estado ON pedido_web (estado, creado_en);
