-- =====================================================
-- BD_REST_LOLA - V2: Platos para llevar dentro de una mesa
-- Ubicación: src/main/resources/db/migration/V2__para_llevar.sql
--
-- para_llevar: el plato va en táper (en una mesa o en un pedido para llevar)
-- extras:      lo que va en la bolsa, gratis (ej. "Cubiertos, Ají, Limón")
-- =====================================================

ALTER TABLE pedido_detalle
    ADD COLUMN para_llevar BOOLEAN NOT NULL DEFAULT FALSE AFTER nota,
    ADD COLUMN extras VARCHAR(120) NULL AFTER para_llevar;

-- Los pedidos para llevar que ya existan quedan marcados como tales
UPDATE pedido_detalle d
JOIN pedido p ON p.id = d.pedido_id
SET d.para_llevar = TRUE
WHERE p.tipo = 'LLEVAR';
