-- =====================================================
-- BD_REST_LOLA - V12: la carne elegida descuenta del stock de su plato
-- Ubicación: src/main/resources/db/migration/V12__stock_de_carnes.sql
-- Ej.: "Tallarines verdes con chuleta" descuenta una porción del plato "Chuleta",
-- igual que la chuleta adicional o pedir el plato "Chuleta". Hígado -> "Hígado frito".
-- =====================================================

ALTER TABLE carne
    ADD COLUMN producto_id INT NULL AFTER activo,
    ADD CONSTRAINT fk_carne_producto FOREIGN KEY (producto_id) REFERENCES producto(id);

-- Se une cada carne con el segundo del mismo nombre (o "<carne> frito/frita")
UPDATE carne c
SET c.producto_id = (
    SELECT p.id
    FROM producto p
    JOIN categoria k ON k.id = p.categoria_id
    WHERE k.codigo = 'SEGUNDO'
      AND p.activo = TRUE
      AND (p.nombre = c.nombre
           OR p.nombre = CONCAT(c.nombre, ' frito')
           OR p.nombre = CONCAT(c.nombre, ' frita'))
    ORDER BY (p.nombre = c.nombre) DESC, p.id
    LIMIT 1
)
WHERE c.producto_id IS NULL;
