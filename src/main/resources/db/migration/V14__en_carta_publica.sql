-- =====================================================
-- BD_REST_LOLA - V14: qué productos se ven en la carta pública (pedidos por el link)
-- Ubicación: src/main/resources/db/migration/V14__en_carta_publica.sql
-- Las bebidas en botella son solo para el local: en la web quedan la Coca-Cola (296 ml y 600 ml)
-- y la chicha. El admin lo cambia en Carta → "Precio y opciones" → "En la carta web".
-- =====================================================

ALTER TABLE producto
    ADD COLUMN en_carta_publica BOOLEAN NOT NULL DEFAULT TRUE AFTER activo;

UPDATE producto p
JOIN categoria k ON k.id = p.categoria_id
SET p.en_carta_publica = FALSE
WHERE k.codigo = 'BEBIDA'
  AND p.nombre NOT IN ('Coca-Cola 296 ml', 'Coca-Cola 600 ml')
  AND p.nombre NOT LIKE 'Chicha%';
