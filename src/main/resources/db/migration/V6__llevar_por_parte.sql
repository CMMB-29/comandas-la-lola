-- =====================================================
-- BD_REST_LOLA - V6: para llevar por separado y Arroz a la cubana a la carta
-- Ubicación: src/main/resources/db/migration/V6__llevar_por_parte.sql
-- =====================================================

-- En un menú, la entrada puede ir para llevar aparte del segundo
-- (ej. la sopa para comer aquí y el segundo para llevar, o al revés)
ALTER TABLE pedido_detalle
    ADD COLUMN entrada_llevar BOOLEAN NOT NULL DEFAULT FALSE;

-- Los menús que ya eran "para llevar" tenían todo en táper
UPDATE pedido_detalle SET entrada_llevar = para_llevar WHERE entrada_id IS NOT NULL;

-- Arroz a la cubana pasa de segundo a plato a la carta (el admin ajusta el precio en la carta)
SET @carta = (SELECT id FROM categoria WHERE codigo = 'CARTA');
SET @segundo = (SELECT id FROM categoria WHERE codigo = 'SEGUNDO');
SET @orden = (SELECT COALESCE(MAX(orden), 0) FROM producto WHERE categoria_id = @carta);
UPDATE producto
SET categoria_id = @carta, precio = 20.00, recargo_menu = 0, orden = @orden + 1
WHERE categoria_id = @segundo AND nombre = 'Arroz a la cubana'
  AND NOT EXISTS (SELECT 1 FROM (SELECT id FROM producto WHERE categoria_id = @carta AND nombre = 'Arroz a la cubana') x);
