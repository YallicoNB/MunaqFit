-- database/etapa4/verificacion_integridad.sql
-- Paquetes 3, 11, 12 y 23: Consultas de invariantes de integridad, catálogo y diagnóstico horario Lima.

-- 1. [Paquete 3 - Catálogo] Bebidas sin receta, recetas huérfanas, insumos sin costo o sin nutrientes
SELECT
    b.id AS bebida_id,
    b.nombre,
    b.activo,
    COUNT(r.id) AS total_insumos,
    CASE WHEN COUNT(r.id) = 0 THEN 'SIN_RECETA' ELSE 'OK' END AS estado_receta,
    CASE
        WHEN b.calorias IS NULL OR b.proteinas IS NULL OR b.carbohidratos IS NULL
          OR b.grasas IS NULL OR b.fibra IS NULL OR b.azucares IS NULL
        THEN 'NUTRICION_PENDIENTE'
        ELSE 'COMPLETO'
    END AS estado_nutricional
FROM bebida b
LEFT JOIN receta r ON r.bebida_id = b.id
GROUP BY b.id, b.nombre, b.activo, b.calorias, b.proteinas, b.carbohidratos, b.grasas, b.fibra, b.azucares
ORDER BY b.id;

-- 2. [Paquete 12 - Hora Lima] Diagnóstico de coherencia temporal en ventas, pagos y auditoría
--    Detecta registros con fecha futura respecto a hora actual de sesión o pago anterior a la venta.
SELECT
    v.id AS venta_id,
    v.numero_pedido,
    v.fecha_hora AS venta_fecha_hora,
    p.fecha_pago AS pago_fecha_hora,
    NOW() AS hora_servidor_actual,
    CASE
        WHEN p.fecha_pago IS NOT NULL AND p.fecha_pago < v.fecha_hora THEN 'PAGO_ANTERIOR_A_VENTA'
        WHEN v.fecha_hora > DATE_ADD(NOW(), INTERVAL 5 MINUTE) THEN 'FECHA_FUTURA_REVISAR_TZ'
        ELSE 'COHERENTE'
    END AS diagnostico_horario
FROM venta v
LEFT JOIN pago p ON p.venta_id = v.id
ORDER BY v.id DESC
LIMIT 25;

-- 3. [Paquete 23 - Términos] Verificación de inmutabilidad de aceptaciones por versión de pedido
SELECT
    at.id AS aceptacion_id,
    at.venta_id,
    v.numero_pedido,
    at.version_aceptada,
    tv.titulo AS titulo_version_en_catalogo,
    tv.activo AS version_sigue_vigente_hoy,
    at.fecha_aceptacion
FROM aceptacion_terminos at
JOIN terminos_version tv ON tv.id = at.terminos_version_id
JOIN venta v ON v.id = at.venta_id
ORDER BY at.venta_id;

-- 4. [Paquete 11 - Invariantes] Pagos duplicados por venta (debe devolver 0 filas)
SELECT venta_id, COUNT(*) AS cantidad_pagos
FROM pago
WHERE estado = 'COMPLETADO'
GROUP BY venta_id
HAVING COUNT(*) > 1;

-- 5. [Paquete 11 - Invariantes] Ventas canceladas con salida de inventario no restituida (debe devolver 0 filas)
SELECT
    v.id AS venta_id,
    v.numero_pedido,
    v.estado,
    SUM(CASE WHEN mi.tipo_movimiento = 'SALIDA' THEN mi.cantidad ELSE 0 END) AS total_salidas,
    SUM(CASE WHEN mi.tipo_movimiento = 'INGRESO' THEN mi.cantidad ELSE 0 END) AS total_restituciones
FROM venta v
JOIN movimiento_inventario mi
  ON mi.tipo_referencia = 'VENTA'
 AND mi.referencia_id = v.id
WHERE v.estado = 'CANCELADO'
GROUP BY v.id, v.numero_pedido, v.estado
HAVING total_salidas > total_restituciones;

-- 6. [Paquete 11 - Invariantes] Entradas repetidas al mismo estado de preparación en una venta (debe devolver 0 filas)
SELECT venta_id, estado, COUNT(*) AS veces_registrado
FROM preparacion_evento
GROUP BY venta_id, estado
HAVING COUNT(*) > 1;