-- =====================================================
-- V9: Menestra y guarnición a elegir SOLO en los platos que las llevan
--   (milanesa, filete, chuleta, pescado frito...). Los demás (tallarines,
--   ají de gallina, escabeche, seco...) ya no muestran esas opciones.
--   El administrador lo cambia en Carta del día ("Menestra y guarnición").
--   Solo agrega una columna: no toca pedidos ni ventas.
-- =====================================================

ALTER TABLE producto
    ADD COLUMN lleva_acompanamiento BOOLEAN NOT NULL DEFAULT FALSE AFTER lleva_carne;

-- Segundos "a la plancha / fritos" que se sirven con menestra o guarnición a elegir
UPDATE producto p JOIN categoria c ON c.id = p.categoria_id
SET p.lleva_acompanamiento = TRUE
WHERE c.codigo = 'SEGUNDO'
  AND p.lleva_carne = FALSE
  AND p.nombre NOT LIKE '%vapor%'
  AND (   p.nombre LIKE 'Milanesa%'
       OR p.nombre LIKE 'Filete%'
       OR p.nombre LIKE 'Chuleta%'
       OR p.nombre LIKE 'Bistec%'
       OR p.nombre LIKE 'Bisteck%'
       OR p.nombre LIKE '%apanad%'
       OR p.nombre LIKE 'Pescado frito%'
       OR p.nombre LIKE 'Hígado frito%'
       OR p.nombre LIKE 'Higado frito%'
       OR p.nombre LIKE 'Pollo frito%'
       OR p.nombre LIKE 'Pollo a la plancha%'
       OR p.nombre LIKE 'Pollo al horno%'
       OR p.nombre LIKE 'Pollada%');
