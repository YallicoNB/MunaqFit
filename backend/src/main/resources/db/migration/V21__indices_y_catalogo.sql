-- V21__indices_y_catalogo.sql
-- Propuesta Integrante 4: Índices de rendimiento para indicadores/reportes y configuración base inactiva.
-- Compatible con MySQL 8 y TiDB Cloud.
-- Nota de catálogo (Paquete 3): Las 21 bebidas cuentan con receta e insumos con costo unitario > 0.
-- Los campos nutricionales (calorias, proteinas, carbohidratos, grasas, fibra, azucares) permanecen NULL
-- al no existir ficha nutricional aprobada en los archivos del proyecto (no se rellenan con ceros).

-- ============================================================================
-- 1. ÍNDICES COMPLEMENTARIOS PARA INDICADORES Y VERIFICACIÓN (Paquete 21)
-- ============================================================================
CREATE INDEX idx_i4_venta_cliente_estado ON venta (cliente_cuenta_id, estado, fecha_hora);
CREATE INDEX idx_i4_pago_estado_fecha ON pago (estado, fecha_pago);
CREATE INDEX idx_i4_prep_evento_venta_estado ON preparacion_evento (venta_id, estado, creado_en);
CREATE INDEX idx_i4_detalle_venta_bebida ON detalle_venta (venta_id, bebida_id);
CREATE INDEX idx_i4_mov_inv_ref ON movimiento_inventario (tipo_referencia, referencia_id, fecha_movimiento);

-- ============================================================================
-- 2. REGLAS BASE DE BENEFICIOS EN ESTADO DESACTIVADO (Paquete 25)
--    Se crean con activo = 0 hasta aprobación formal de porcentajes y vigencia.
-- ============================================================================
INSERT INTO beneficio_regla (
    codigo, nombre, tipo_descuento, valor_descuento, umbral_pedidos,
    acumulable, regla_29_febrero, activo, vigente_desde, vigente_hasta, actualizado_en
)
SELECT
    'DECIMO_PEDIDO',
    'Descuento por décimo pedido pagado (Pendiente aprobación)',
    'PORCENTAJE',
    0.00,
    10,
    0,
    'NO_APLICA',
    0,
    NULL,
    NULL,
    NOW()
WHERE NOT EXISTS (
    SELECT 1 FROM beneficio_regla WHERE codigo = 'DECIMO_PEDIDO'
);

INSERT INTO beneficio_regla (
    codigo, nombre, tipo_descuento, valor_descuento, umbral_pedidos,
    acumulable, regla_29_febrero, activo, vigente_desde, vigente_hasta, actualizado_en
)
SELECT
    'CUMPLEANIOS',
    'Beneficio por mes/día de cumpleaños (Pendiente aprobación)',
    'PORCENTAJE',
    0.00,
    NULL,
    0,
    '28_FEB',
    0,
    NULL,
    NULL,
    NOW()
WHERE NOT EXISTS (
    SELECT 1 FROM beneficio_regla WHERE codigo = 'CUMPLEANIOS'
);