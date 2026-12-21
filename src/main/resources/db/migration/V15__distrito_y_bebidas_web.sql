-- =====================================================
-- BD_REST_LOLA - V15: distrito del delivery y lo que se ve en la carta web
-- Ubicación: src/main/resources/db/migration/V15__distrito_y_bebidas_web.sql
-- =====================================================

-- El delivery pide el distrito (obligatorio), aparte de la dirección
ALTER TABLE pedido_web
    ADD COLUMN distrito VARCHAR(60) NULL AFTER direccion;

-- En la carta web, de bebidas y adicionales solo va esto (lo demás es solo para el local).
-- El admin lo cambia en Carta → "Precio y opciones" → "En la carta web".
UPDATE producto p
JOIN categoria k ON k.id = p.categoria_id
SET p.en_carta_publica = p.nombre IN (
        'Coca-Cola 600 ml', 'Coca-Cola Zero 600 ml',
        'Inca Kola 600 ml', 'Inca Kola Zero 600 ml',
        'Chicha 1 L',
        'Huevo frito', 'Porción de arroz', 'Porción de papas fritas')
WHERE k.codigo IN ('BEBIDA', 'ADICIONAL');
