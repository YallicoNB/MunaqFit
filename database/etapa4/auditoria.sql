
-- database/etapa4/auditoria.sql
-- Paquete 16: Registro idempotente de eventos de auditoría y consulta paginable.
-- Regla de seguridad: Nunca almacenar hashes de contraseña, tokens, firmas, tarjetas ni cuerpos completos.

-- 1. Inserción de evento ficticio de prueba (repetir el mismo ID no duplica)
INSERT IGNORE INTO auditoria_evento (
    id, actor_id, actor_tipo, actor_identificador, accion, entidad, entidad_id,
    fecha_evento, motivo, valor_anterior, valor_nuevo
) VALUES (
    'EVT-I4-DEMO-0001',
    1,
    'ADMIN',
    'admin@munaqfit.pe',
    'ACTUALIZAR_PRECIO_BEBIDA',
    'bebida',
    '1',
    '2026-12-08 11:30:00',
    'Ajuste de prueba controlada etapa 4',
    '{"precio": 15.00}',
    '{"precio": 16.00}'
);

-- Repetición intencional del mismo ID para comprobar idempotencia (0 rows affected)
INSERT IGNORE INTO auditoria_evento (
    id, actor_id, actor_tipo, actor_identificador, accion, entidad, entidad_id,
    fecha_evento, motivo, valor_anterior, valor_nuevo
) VALUES (
    'EVT-I4-DEMO-0001',
    1,
    'ADMIN',
    'admin@munaqfit.pe',
    'ACTUALIZAR_PRECIO_BEBIDA',
    'bebida',
    '1',
    '2026-12-08 11:30:00',
    'Intento duplicado',
    '{"precio": 15.00}',
    '{"precio": 16.00}'
);

-- 2. Consulta paginable por actor, rango de fecha Lima y entidad (Contrato sección 7.3)
SELECT
    id,
    actor_id,
    actor_tipo,
    actor_identificador,
    accion,
    entidad,
    entidad_id,
    fecha_evento AS fecha_lima,
    motivo,
    valor_anterior,
    valor_nuevo
FROM auditoria_evento
WHERE actor_tipo = 'ADMIN'
  AND entidad = 'bebida'
  AND fecha_evento BETWEEN '2026-12-01 00:00:00' AND '2026-12-31 23:59:59'
ORDER BY fecha_evento DESC, id DESC
LIMIT 20 OFFSET 0;