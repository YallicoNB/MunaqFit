-- database/etapa4/disponibilidad.sql
-- Paquete 24: Disponibilidad teórica por bebida según stock actual de insumos y contraste de carrito.
-- Reglas:
--   - Disponibilidad individual = mínimo de FLOOR(stock_actual / cantidad_receta) entre sus insumos.
--   - Sin receta válida (0 insumos o cantidad <= 0), disponible = 0 y unidades_disponibles = 0.
--   - Para múltiples bebidas en un carrito que comparten insumo, contrastar la suma agregada de insumos.

-- 1. Disponibilidad individual por bebida (incluye catálogo 1..21 y fixtures 9001..9003)
SELECT
    b.id AS bebida_id,
    b.nombre AS bebida_nombre,
    b.activo,
    COUNT(r.id) AS total_insumos_receta,
    CASE
        WHEN b.activo = 0 OR COUNT(r.id) = 0 THEN 0
        WHEN SUM(CASE WHEN p.id IS NULL OR r.cantidad <= 0 THEN 1 ELSE 0 END) > 0 THEN 0
        ELSE COALESCE(MIN(FLOOR(p.stock_actual / r.cantidad)), 0)
    END AS unidades_disponibles,
    CASE
        WHEN b.activo = 1
         AND COUNT(r.id) > 0
         AND SUM(CASE WHEN p.id IS NULL OR r.cantidad <= 0 THEN 1 ELSE 0 END) = 0
         AND COALESCE(MIN(FLOOR(p.stock_actual / r.cantidad)), 0) >= 1
        THEN 1
        ELSE 0
    END AS disponible
FROM bebida b
LEFT JOIN receta r ON r.bebida_id = b.id
LEFT JOIN producto p ON p.id = r.producto_id
GROUP BY b.id, b.nombre, b.activo
ORDER BY b.id;

-- 2. Contraste de carrito multi-bebida con insumo compartido (Ej: 10 unidades de Bebida 1 y 10 de Bebida 2)
--    Muestra por cada insumo involucrado si el stock_actual cubre la demanda combinada del carrito.
WITH carrito_simulado AS (
    SELECT 1 AS bebida_id, 10 AS cantidad_pedida
    UNION ALL
    SELECT 2 AS bebida_id, 10 AS cantidad_pedida
)
SELECT
    p.id AS producto_id,
    p.nombre AS insumo_nombre,
    p.unidad_medida,
    p.stock_actual,
    SUM(cs.cantidad_pedida * r.cantidad) AS consumo_total_carrito,
    ROUND(p.stock_actual - SUM(cs.cantidad_pedida * r.cantidad), 3) AS remanente_estimado,
    CASE
        WHEN p.stock_actual >= SUM(cs.cantidad_pedida * r.cantidad) THEN 1
        ELSE 0
    END AS stock_suficiente
FROM carrito_simulado cs
JOIN receta r ON r.bebida_id = cs.bebida_id
JOIN producto p ON p.id = r.producto_id
GROUP BY p.id, p.nombre, p.unidad_medida, p.stock_actual
ORDER BY stock_suficiente ASC, p.id ASC;