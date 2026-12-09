-- database/etapa4/indicadores.sql
-- Paquete 21: Indicadores operativos de tiempos, unicidad de pagos, conflictos y planes de ejecución.
-- Nota metodológica: Los valores observados corresponden al entorno de pruebas (munaqfit_staging)
-- con muestra controlada; no representan tiempos de pasarela real ni mejoras porcentuales sin línea base previa.

-- 1. Tiempos entre creación de pedido, pago completado y eventos de preparación (en segundos)
SELECT
    v.id AS venta_id,
    v.numero_pedido,
    v.origen,
    v.estado AS estado_venta,
    v.fecha_hora AS creado_en,
    p.fecha_pago AS pagado_en,
    TIMESTAMPDIFF(SECOND, v.fecha_hora, p.fecha_pago) AS segundos_registro_a_pago,
    MIN(pe.creado_en) AS primer_evento_prep,
    MAX(pe.creado_en) AS ultimo_evento_prep,
    TIMESTAMPDIFF(SECOND, p.fecha_pago, MAX(pe.creado_en)) AS segundos_pago_a_ultimo_evento_prep
FROM venta v
LEFT JOIN pago p ON p.venta_id = v.id AND p.estado = 'COMPLETADO'
LEFT JOIN preparacion_evento pe ON pe.venta_id = v.id
GROUP BY v.id, v.numero_pedido, v.origen, v.estado, v.fecha_hora, p.fecha_pago
ORDER BY v.id DESC
LIMIT 25;

-- 2. Resumen de unicidad de pagos y conflictos registrados en intentos/buzón
SELECT
    (SELECT COUNT(*) FROM venta WHERE estado = 'PAGADO') AS total_ventas_pagadas,
    (SELECT COUNT(*) FROM pago WHERE estado = 'COMPLETADO') AS total_pagos_completados,
    (SELECT COUNT(*) FROM (
        SELECT venta_id FROM pago WHERE estado = 'COMPLETADO' GROUP BY venta_id HAVING COUNT(*) > 1
    ) dup) AS ventas_con_pago_duplicado,
    (SELECT COUNT(*) FROM intento_pago WHERE estado <> 'APROBADO' AND estado <> 'COMPLETADO') AS intentos_fallidos_o_pendientes,
    (SELECT COUNT(*) FROM webhook_buzon WHERE procesado = 0) AS webhooks_pendientes;

-- 3. Verificación de plan de ejecución (EXPLAIN) aprovechando índices de V21
EXPLAIN SELECT id, numero_pedido, total, fecha_hora
FROM venta
WHERE cliente_cuenta_id = 9001 AND estado = 'PAGADO'
ORDER BY fecha_hora DESC;