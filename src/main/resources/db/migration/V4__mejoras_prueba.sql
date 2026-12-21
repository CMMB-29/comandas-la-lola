-- =====================================================
-- BD_REST_LOLA - V4: mejoras después de la prueba en el restaurante
-- Ubicación: src/main/resources/db/migration/V4__mejoras_prueba.sql
-- =====================================================

-- Delivery: monto que se cobra aparte en un pedido para llevar (0 = recojo)
ALTER TABLE pedido
    ADD COLUMN costo_delivery DECIMAL(10,2) NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_pedido_delivery CHECK (costo_delivery >= 0);

-- La cocina ve si el mozo cambió una línea después de enviarla
ALTER TABLE pedido_detalle
    ADD COLUMN editado BOOLEAN NOT NULL DEFAULT FALSE,
    -- En un menú, la cocina marca la entrada como lista antes que el segundo
    ADD COLUMN entrada_lista BOOLEAN NOT NULL DEFAULT FALSE;

-- Platos nuevos (segundos, S/ 12 solos). El admin los activa en "Carta del día".
SET @segundo = (SELECT id FROM categoria WHERE codigo = 'SEGUNDO');
SET @orden = (SELECT COALESCE(MAX(orden), 0) FROM producto WHERE categoria_id = @segundo);
INSERT INTO producto (categoria_id, nombre, precio, lleva_presa, orden)
SELECT @segundo, 'Pescado al vapor', 12.00, FALSE, @orden + 1 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM producto WHERE categoria_id = @segundo AND nombre = 'Pescado al vapor');
INSERT INTO producto (categoria_id, nombre, precio, lleva_presa, orden)
SELECT @segundo, 'Arroz a la cubana', 12.00, FALSE, @orden + 2 FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM producto WHERE categoria_id = @segundo AND nombre = 'Arroz a la cubana');

-- Menú con ceviche: S/ 15 + 5 = S/ 20 en salón (el admin lo puede cambiar en la carta)
UPDATE producto p
JOIN categoria c ON c.id = p.categoria_id
SET p.recargo_menu = 5.00
WHERE c.codigo = 'ENTRADA' AND p.nombre = 'Ceviche';
