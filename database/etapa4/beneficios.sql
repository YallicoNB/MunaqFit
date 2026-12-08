-- database/etapa4/beneficios.sql
-- Paquete 25: Elegibilidad de beneficios (cumpleaños y décimo pedido pagado) y control de canjes únicos.
-- Reglas:
--   - Solo cuentan ventas con cliente_cuenta_id NOT NULL y estado = 'PAGADO' (invitados y cancelados excluidos).
--   - No se usa cliente_fidelidad.visitas ni visita_cliente como prueba de compra pagada.
--   - Promociones desactivadas (activo = 0) hasta aprobación de reglas comerciales.

-- 1. Estado de elegibilidad por cliente de prueba (Contrato sección 7.3: GET /api/cliente/beneficios)
SELECT
    cc.id AS cliente_cuenta_id,
    cc.nombre,
    cc.fecha_nacimiento,
    COUNT(DISTINCT v.id) AS pedidos_pagados,
    CASE
        WHEN MOD(COUNT(DISTINCT v.id), 10) = 0 AND COUNT(DISTINCT v.id) > 0 THEN 0
        ELSE 10 - MOD(COUNT(DISTINCT v.id), 10)
    END AS restantes_para_decimo,
    CASE
        WHEN cc.fecha_nacimiento IS NULL THEN 0
        WHEN MONTH(cc.fecha_nacimiento) = MONTH(CURDATE())
         AND DAY(cc.fecha_nacimiento) = DAY(CURDATE()) THEN 1
        WHEN MONTH(cc.fecha_nacimiento) = 2 AND DAY(cc.fecha_nacimiento) = 29
         AND MONTH(CURDATE()) = 2 AND DAY(CURDATE()) = 28
         AND DAY(LAST_DAY(CURDATE())) = 28 THEN 1
        ELSE 0
    END AS cumpleanios_elegible_bruto,
    CASE
        WHEN (MOD(COUNT(DISTINCT v.id) + 1, 10) = 0) THEN 1
        ELSE 0
    END AS descuento_decimo_elegible_bruto,
    COALESCE((SELECT MAX(activo) FROM beneficio_regla WHERE codigo IN ('DECIMO_PEDIDO', 'CUMPLEANIOS')), 0) AS promociones_activas
FROM cliente_cuenta cc
LEFT JOIN venta v
    ON v.cliente_cuenta_id = cc.id
   AND v.estado = 'PAGADO'
WHERE cc.id IN (9001, 9002, 9003, 9004)
GROUP BY cc.id, cc.nombre, cc.fecha_nacimiento
ORDER BY cc.id;

-- 2. Prueba de registro de canje con clave única (cliente_cuenta_id, beneficio_codigo, periodo_clave)
INSERT IGNORE INTO beneficio_canje (
    cliente_cuenta_id, beneficio_codigo, periodo_clave, venta_id, monto_descuento, estado, fecha_canje
) VALUES (
    9002, 'CUMPLEANIOS', '2026', NULL, 0.00, 'RESERVADO', '2026-12-08 12:00:00'
);

-- Segundo intento en el mismo período 2026: debe ignorarse / rechazarse por uk_beneficio_canje_cliente_periodo
INSERT IGNORE INTO beneficio_canje (
    cliente_cuenta_id, beneficio_codigo, periodo_clave, venta_id, monto_descuento, estado, fecha_canje
) VALUES (
    9002, 'CUMPLEANIOS', '2026', NULL, 0.00, 'RESERVADO', '2026-12-08 12:05:00'
);

SELECT id, cliente_cuenta_id, beneficio_codigo, periodo_clave, estado, fecha_canje
FROM beneficio_canje
WHERE cliente_cuenta_id = 9002;