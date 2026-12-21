-- =====================================================
-- V7: Presa o carne DOBLE
--   Un plato puede llevar una segunda presa (pierna + pecho) o una segunda carne
--   (filete + milanesa). Se cobra un extra, que el administrador cambia en la Carta.
--   Solo agrega columnas y un dato de configuración: no toca pedidos ni ventas.
-- =====================================================

ALTER TABLE pedido_detalle
    ADD COLUMN presa2_id INT NULL AFTER presa_id,
    ADD COLUMN carne2_id INT NULL AFTER carne_id,
    ADD CONSTRAINT fk_detalle_presa2 FOREIGN KEY (presa2_id) REFERENCES presa(id),
    ADD CONSTRAINT fk_detalle_carne2 FOREIGN KEY (carne2_id) REFERENCES carne(id);

INSERT INTO configuracion (clave, valor, descripcion)
SELECT 'PRECIO_PRESA_EXTRA', '5.00', 'Extra por la segunda presa o carne (presa doble)' FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM configuracion WHERE clave = 'PRECIO_PRESA_EXTRA');
