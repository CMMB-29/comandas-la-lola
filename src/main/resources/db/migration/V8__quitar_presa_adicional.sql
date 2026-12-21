-- =====================================================
-- V8: "Presa adicional" ya no hace falta: ahora se pide "Presa doble" en el mismo plato.
--   Se desactiva (no se borra) para que los pedidos y ventas antiguos sigan intactos.
-- =====================================================
UPDATE producto p
JOIN categoria c ON c.id = p.categoria_id
SET p.activo = FALSE, p.disponible = FALSE
WHERE c.codigo = 'ADICIONAL' AND p.nombre = 'Presa adicional';
