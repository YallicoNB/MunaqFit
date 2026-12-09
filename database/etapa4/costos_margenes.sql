-- database/etapa4/costos_margenes.sql
-- Paquete 17: Estimación actual de costos por receta, precio base sin IGV y margen por bebida.
-- Reglas:
--   - Sin conversión oculta de unidades (receta.cantidad está expresada en producto.unidad_medida).
--   - Si falta receta o algún insumo tiene costo_unitario <= 0/NULL, calculable = 0 (no se reporta 100% de margen).
--   - Es estimación actual basada en catálogo vigente, no contabilidad ni utilidad histórica.

-- 1. Consulta principal de costos y márgenes (Contrato sección 7.3)
SELECT
    b.id AS bebida_id,
    b.nombre AS bebida_nombre,
    b.precio AS precio_con_igv,
    CASE
        WHEN COUNT(r.id) = 0
          OR SUM(CASE WHEN p.id IS NULL OR p.costo_unitario IS NULL OR p.costo_unitario <= 0 THEN 1 ELSE 0 END) > 0
        THEN NULL
        ELSE ROUND(SUM(r.cantidad * p.costo_unitario), 2)
    END AS costo_estimado,
    ROUND(b.precio / (1 + COALESCE((SELECT CAST(valor AS DECIMAL(5,4)) FROM parametro WHERE codigo = 'IGV_TASA' LIMIT 1), 0.1800)), 2) AS precio_sin_igv,
    CASE
        WHEN COUNT(r.id) = 0
          OR SUM(CASE WHEN p.id IS NULL OR p.costo_unitario IS NULL OR p.costo_unitario <= 0 THEN 1 ELSE 0 END) > 0
        THEN NULL
        ELSE ROUND(
            (b.precio / (1 + COALESCE((SELECT CAST(valor AS DECIMAL(5,4)) FROM parametro WHERE codigo = 'IGV_TASA' LIMIT 1), 0.1800)))
            - SUM(r.cantidad * p.costo_unitario),
            2
        )
    END AS margen_estimado,
    CASE
        WHEN COUNT(r.id) = 0
          OR SUM(CASE WHEN p.id IS NULL OR p.costo_unitario IS NULL OR p.costo_unitario <= 0 THEN 1 ELSE 0 END) > 0
          OR (b.precio / (1 + COALESCE((SELECT CAST(valor AS DECIMAL(5,4)) FROM parametro WHERE codigo = 'IGV_TASA' LIMIT 1), 0.1800))) <= 0
        THEN NULL
        ELSE ROUND(
            (
                ((b.precio / (1 + COALESCE((SELECT CAST(valor AS DECIMAL(5,4)) FROM parametro WHERE codigo = 'IGV_TASA' LIMIT 1), 0.1800)))
                - SUM(r.cantidad * p.costo_unitario))
                / (b.precio / (1 + COALESCE((SELECT CAST(valor AS DECIMAL(5,4)) FROM parametro WHERE codigo = 'IGV_TASA' LIMIT 1), 0.1800)))
            ) * 100,
            2
        )
    END AS margen_porcentaje,
    CASE
        WHEN COUNT(r.id) = 0
          OR SUM(CASE WHEN p.id IS NULL OR p.costo_unitario IS NULL OR p.costo_unitario <= 0 THEN 1 ELSE 0 END) > 0
        THEN 0
        ELSE 1
    END AS calculable
FROM bebida b
LEFT JOIN receta r ON r.bebida_id = b.id
LEFT JOIN producto p ON p.id = r.producto_id
GROUP BY b.id, b.nombre, b.precio
ORDER BY b.id;

-- 2. Desglose por insumo para verificación manual (Bebida 1 'Atomic' y casos borde 9001..9003)
SELECT
    b.id AS bebida_id,
    b.nombre AS bebida_nombre,
    p.id AS producto_id,
    p.nombre AS insumo_nombre,
    p.unidad_medida,
    r.cantidad AS cantidad_receta,
    p.costo_unitario,
    ROUND(r.cantidad * p.costo_unitario, 4) AS costo_parcial_insumo
FROM bebida b
LEFT JOIN receta r ON r.bebida_id = b.id
LEFT JOIN producto p ON p.id = r.producto_id
WHERE b.id IN (1, 9001, 9002, 9003)
ORDER BY b.id, p.id;