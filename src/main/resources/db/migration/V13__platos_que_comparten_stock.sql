-- =====================================================
-- BD_REST_LOLA - V13: platos que usan las porciones de otro plato
-- Ubicación: src/main/resources/db/migration/V13__platos_que_comparten_stock.sql
-- Ej.: "Filete al vapor" descuenta del plato "Filete" y "Pescado al vapor" de "Pescado frito".
-- Así cada carne tiene un solo contador, se pida como se pida.
-- =====================================================

ALTER TABLE producto
    ADD COLUMN stock_de_id INT NULL AFTER stock,
    ADD CONSTRAINT fk_producto_stock_de FOREIGN KEY (stock_de_id) REFERENCES producto(id);

-- Cada segundo o plato a la carta que empieza con el nombre de una carne ("Filete al vapor",
-- "Chuleta a lo pobre") usa las porciones del plato de esa carne (el que se eligió en "Stock de cada carne").
-- No se tocan los platos con carne a elegir (tallarines) ni los que ya son el plato de una carne.
UPDATE producto p
JOIN categoria k ON k.id = p.categoria_id
JOIN carne c ON c.producto_id IS NOT NULL
            AND c.producto_id <> p.id
            AND p.nombre LIKE CONCAT(c.nombre, ' %')
SET p.stock_de_id = c.producto_id
WHERE k.codigo IN ('SEGUNDO', 'CARTA')
  AND p.activo = TRUE
  AND p.lleva_carne = FALSE
  AND p.stock_de_id IS NULL
  AND p.id NOT IN (SELECT x.producto_id FROM (SELECT producto_id FROM carne WHERE producto_id IS NOT NULL) x);
