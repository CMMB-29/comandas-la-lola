-- =====================================================
-- BD_REST_LOLA - V5: carne a elegir
-- Ubicación: src/main/resources/db/migration/V5__carnes_del_dia.sql
-- Deja listos los tallarines para escoger la carne del día y agrega Pescado.
-- =====================================================

-- Los tallarines piden escoger la carne (milanesa, filete, chuleta, pescado...)
UPDATE producto p
JOIN categoria c ON c.id = p.categoria_id
SET p.lleva_carne = TRUE
WHERE c.codigo = 'SEGUNDO'
  AND p.nombre IN ('Tallarines verdes', 'Tallarines rojos');

-- Pescado como carne a elegir
INSERT INTO carne (nombre, disponible, activo)
SELECT 'Pescado', TRUE, TRUE FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM carne WHERE nombre = 'Pescado');

-- Las carnes de siempre quedan activas (el admin apaga las que no haya en "Carnes del día")
UPDATE carne SET activo = TRUE, disponible = TRUE
WHERE nombre IN ('Filete', 'Milanesa', 'Chuleta', 'Pescado');
