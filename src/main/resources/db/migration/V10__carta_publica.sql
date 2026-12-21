-- =====================================================
-- V10: Carta pública para pedir por WhatsApp
--   El cliente abre /carta, arma su pedido y lo manda al WhatsApp del restaurante.
--   El administrador pone el número y activa o apaga la carta en "Carta del día".
--   Solo agrega datos de configuración: no toca pedidos ni ventas.
-- =====================================================

INSERT INTO configuracion (clave, valor, descripcion)
SELECT 'WHATSAPP_PEDIDOS', '51934557285', 'Número de WhatsApp que recibe los pedidos de la carta pública (con código de país)' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM configuracion WHERE clave = 'WHATSAPP_PEDIDOS');

INSERT INTO configuracion (clave, valor, descripcion)
SELECT 'CARTA_PUBLICA', 'false', 'Carta pública activa (true/false)' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM configuracion WHERE clave = 'CARTA_PUBLICA');

INSERT INTO configuracion (clave, valor, descripcion)
SELECT 'PRECIO_DELIVERY', '5.00', 'Costo del delivery en los pedidos de la carta pública' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM configuracion WHERE clave = 'PRECIO_DELIVERY');
