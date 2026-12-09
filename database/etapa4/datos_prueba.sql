
-- database/etapa4/datos_prueba.sql
-- Escenarios ficticios reproducibles e idempotentes (IDs >= 9000) para verificación de etapa 4.
-- No altera ni elimina registros existentes de otros entornos.

-- 1. Clientes de prueba (cumpleaños hoy, 29 de febrero, fecha ausente y 9/10 pedidos)
INSERT IGNORE INTO cliente_cuenta (
    id, nombre, celular, email, password, activo, fecha_nacimiento, creado_en, intentos_fallidos, bloqueado_hasta
) VALUES
    (9001, 'Cliente Prueba Nueve Pedidos', '999000901', 'i4_cliente9@munaqfit.test', '$2a$10$hashDemoNoUsarLoginReal000000000000000000000000000001', 1, '1998-05-15', '2026-11-01 10:00:00', 0, NULL),
    (9002, 'Cliente Prueba Cumple Hoy',     '999000902', 'i4_cumple@munaqfit.test',   '$2a$10$hashDemoNoUsarLoginReal000000000000000000000000000002', 1, '1999-12-08', '2026-11-02 10:00:00', 0, NULL),
    (9003, 'Cliente Prueba Sin Nacimiento','999000903', 'i4_sinnac@munaqfit.test',   '$2a$10$hashDemoNoUsarLoginReal000000000000000000000000000003', 1, NULL,         '2026-11-03 10:00:00', 0, NULL),
    (9004, 'Cliente Prueba Febrero 29',    '999000904', 'i4_feb29@munaqfit.test',    '$2a$10$hashDemoNoUsarLoginReal000000000000000000000000000004', 1, '2000-02-29', '2026-11-04 10:00:00', 0, NULL);

-- 2. Bebidas y productos de prueba para casos borde (sin receta, stock cero y costo faltante)
INSERT IGNORE INTO producto (
    id, nombre, categoria_id, stock_actual, stock_minimo, stock_critico, unidad_medida, costo_unitario, fecha_caducidad, ultima_reposicion, version
) VALUES
    (9001, 'Insumo Prueba Agotado', 1, 0.000, 5.000, 2.000, 'UNIDAD', 2.5000, NULL, NOW(), 0),
    (9002, 'Insumo Prueba Sin Costo', 1, 10.000, 2.000, 1.000, 'KG', 0.0000, NULL, NOW(), 0);

INSERT IGNORE INTO bebida (
    id, nombre, descripcion, precio, categoria_id, imagen_url, tiempo_preparacion, activo,
    calorias, proteinas, carbohidratos, grasas, fibra, azucares
) VALUES
    (9001, 'Bebida Prueba Sin Receta', 'Fixture sin insumos asignados', 15.00, 1, NULL, 5, 1, NULL, NULL, NULL, NULL, NULL, NULL),
    (9002, 'Bebida Prueba Stock Cero', 'Fixture con insumo en stock 0', 18.00, 1, NULL, 5, 1, NULL, NULL, NULL, NULL, NULL, NULL),
    (9003, 'Bebida Prueba Costo Faltante', 'Fixture con insumo costo 0', 20.00, 1, NULL, 5, 1, NULL, NULL, NULL, NULL, NULL, NULL);

INSERT IGNORE INTO receta (id, bebida_id, producto_id, cantidad, paso_instruccion) VALUES
    (9001, 9002, 9001, 1.000, 'Paso prueba stock cero'),
    (9002, 9003, 9002, 0.250, 'Paso prueba costo faltante');

-- 3. Ventas de prueba para Cliente 9001:
--    9 PAGADAS (9101..9109), 1 PENDIENTE (9110), 1 CANCELADA (9111), y 1 INVITADO PAGADA (9112)
INSERT IGNORE INTO venta (
    id, usuario_id, fecha_hora, mesa, tipo_venta, subtotal, igv_tasa, igv, total,
    estado, notas, numero_pedido, version, origen, cliente_cuenta_id,
    contacto_nombre, contacto_celular, contacto_email, estado_preparacion, preparacion_minutos, listo_estimado_en
) VALUES
    (9101, NULL, '2026-12-01 10:00:00', NULL, 'RECOJO', 13.56, 0.1800, 2.44, 16.00, 'PAGADO', 'Fixture 1/9', 'I4-PED-9101', 1, 'TIENDA', 9001, 'Cliente 9', '999000901', 'i4_cliente9@munaqfit.test', 'ENTREGADO', 8, '2026-12-01 10:08:00'),
    (9102, NULL, '2026-12-01 12:00:00', NULL, 'RECOJO', 13.56, 0.1800, 2.44, 16.00, 'PAGADO', 'Fixture 2/9', 'I4-PED-9102', 1, 'TIENDA', 9001, 'Cliente 9', '999000901', 'i4_cliente9@munaqfit.test', 'ENTREGADO', 8, '2026-12-01 12:08:00'),
    (9103, NULL, '2026-12-02 10:00:00', NULL, 'RECOJO', 13.56, 0.1800, 2.44, 16.00, 'PAGADO', 'Fixture 3/9', 'I4-PED-9103', 1, 'TIENDA', 9001, 'Cliente 9', '999000901', 'i4_cliente9@munaqfit.test', 'ENTREGADO', 8, '2026-12-02 10:08:00'),
    (9104, NULL, '2026-12-02 15:00:00', NULL, 'RECOJO', 13.56, 0.1800, 2.44, 16.00, 'PAGADO', 'Fixture 4/9', 'I4-PED-9104', 1, 'TIENDA', 9001, 'Cliente 9', '999000901', 'i4_cliente9@munaqfit.test', 'ENTREGADO', 8, '2026-12-02 15:08:00'),
    (9105, NULL, '2026-12-03 10:00:00', NULL, 'RECOJO', 13.56, 0.1800, 2.44, 16.00, 'PAGADO', 'Fixture 5/9', 'I4-PED-9105', 1, 'TIENDA', 9001, 'Cliente 9', '999000901', 'i4_cliente9@munaqfit.test', 'ENTREGADO', 8, '2026-12-03 10:08:00'),
    (9106, NULL, '2026-12-04 10:00:00', NULL, 'RECOJO', 13.56, 0.1800, 2.44, 16.00, 'PAGADO', 'Fixture 6/9', 'I4-PED-9106', 1, 'TIENDA', 9001, 'Cliente 9', '999000901', 'i4_cliente9@munaqfit.test', 'ENTREGADO', 8, '2026-12-04 10:08:00'),
    (9107, NULL, '2026-12-05 10:00:00', NULL, 'RECOJO', 13.56, 0.1800, 2.44, 16.00, 'PAGADO', 'Fixture 7/9', 'I4-PED-9107', 1, 'TIENDA', 9001, 'Cliente 9', '999000901', 'i4_cliente9@munaqfit.test', 'ENTREGADO', 8, '2026-12-05 10:08:00'),
    (9108, NULL, '2026-12-06 10:00:00', NULL, 'RECOJO', 13.56, 0.1800, 2.44, 16.00, 'PAGADO', 'Fixture 8/9', 'I4-PED-9108', 1, 'TIENDA', 9001, 'Cliente 9', '999000901', 'i4_cliente9@munaqfit.test', 'ENTREGADO', 8, '2026-12-06 10:08:00'),
    (9109, NULL, '2026-12-07 10:00:00', NULL, 'RECOJO', 13.56, 0.1800, 2.44, 16.00, 'PAGADO', 'Fixture 9/9', 'I4-PED-9109', 1, 'TIENDA', 9001, 'Cliente 9', '999000901', 'i4_cliente9@munaqfit.test', 'ENTREGADO', 8, '2026-12-07 10:08:00'),
    (9110, NULL, '2026-12-08 09:00:00', NULL, 'RECOJO', 13.56, 0.1800, 2.44, 16.00, 'PENDIENTE', 'Fixture no pagado', 'I4-PED-9110', 1, 'TIENDA', 9001, 'Cliente 9', '999000901', 'i4_cliente9@munaqfit.test', 'PENDIENTE', 8, NULL),
    (9111, NULL, '2026-12-08 09:30:00', NULL, 'RECOJO', 13.56, 0.1800, 2.44, 16.00, 'CANCELADO', 'Fixture cancelado', 'I4-PED-9111', 1, 'TIENDA', 9001, 'Cliente 9', '999000901', 'i4_cliente9@munaqfit.test', 'CANCELADO', 8, NULL),
    (9112, NULL, '2026-12-08 10:00:00', NULL, 'RECOJO', 13.56, 0.1800, 2.44, 16.00, 'PAGADO', 'Fixture invitado', 'I4-PED-9112', 1, 'TIENDA', NULL, 'Invitado Demo', '999000999', 'invitado@munaqfit.test', 'ENTREGADO', 8, '2026-12-08 10:08:00');

INSERT IGNORE INTO detalle_venta (id, venta_id, bebida_id, cantidad, precio_unitario, subtotal) VALUES
    (9101, 9101, 1, 1, 16.00, 16.00),
    (9102, 9102, 1, 1, 16.00, 16.00),
    (9103, 9103, 1, 1, 16.00, 16.00),
    (9104, 9104, 1, 1, 16.00, 16.00),
    (9105, 9105, 1, 1, 16.00, 16.00),
    (9106, 9106, 1, 1, 16.00, 16.00),
    (9107, 9107, 1, 1, 16.00, 16.00),
    (9108, 9108, 1, 1, 16.00, 16.00),
    (9109, 9109, 1, 1, 16.00, 16.00),
    (9112, 9112, 1, 1, 16.00, 16.00);

INSERT IGNORE INTO pago (id, venta_id, monto_pagado, monto_cambio, tipo_pago, numero_operacion, banco, fecha_pago, estado) VALUES
    (9101, 9101, 16.00, 0.00, 'YAPE', 'OP-I4-9101', 'BCP', '2026-12-01 10:01:30', 'COMPLETADO'),
    (9102, 9102, 16.00, 0.00, 'YAPE', 'OP-I4-9102', 'BCP', '2026-12-01 12:01:10', 'COMPLETADO'),
    (9103, 9103, 16.00, 0.00, 'YAPE', 'OP-I4-9103', 'BCP', '2026-12-02 10:01:05', 'COMPLETADO'),
    (9104, 9104, 16.00, 0.00, 'YAPE', 'OP-I4-9104', 'BCP', '2026-12-02 15:02:00', 'COMPLETADO'),
    (9105, 9105, 16.00, 0.00, 'YAPE', 'OP-I4-9105', 'BCP', '2026-12-03 10:01:20', 'COMPLETADO'),
    (9106, 9106, 16.00, 0.00, 'YAPE', 'OP-I4-9106', 'BCP', '2026-12-04 10:01:15', 'COMPLETADO'),
    (9107, 9107, 16.00, 0.00, 'YAPE', 'OP-I4-9107', 'BCP', '2026-12-05 10:01:40', 'COMPLETADO'),
    (9108, 9108, 16.00, 0.00, 'YAPE', 'OP-I4-9108', 'BCP', '2026-12-06 10:01:10', 'COMPLETADO'),
    (9109, 9109, 16.00, 0.00, 'YAPE', 'OP-I4-9109', 'BCP', '2026-12-07 10:01:50', 'COMPLETADO'),
    (9112, 9112, 16.00, 0.00, 'EFECTIVO', NULL, NULL, '2026-12-08 10:01:00', 'COMPLETADO');

-- 4. Dos versiones de términos y aceptaciones históricas inmutables (Paquete 23)
INSERT IGNORE INTO terminos_version (id, version, titulo, contenido, vigente_desde, activo, creado_en) VALUES
    (9001, 'demo-v1', 'Términos y Condiciones v1 (Histórica)', 'Texto de demostracion v1', '2026-12-01 08:00:00', 0, '2026-12-01 08:00:00'),
    (9002, 'demo-v2', 'Términos y Condiciones v2 (Vigente)',   'Texto de demostracion v2', '2026-12-05 08:00:00', 1, '2026-12-05 08:00:00');

INSERT IGNORE INTO aceptacion_terminos (id, venta_id, terminos_version_id, version_aceptada, cliente_cuenta_id, fecha_aceptacion, origen) VALUES
    (9001, 9101, 9001, 'demo-v1', 9001, '2026-12-01 09:59:50', 'TIENDA'),
    (9002, 9108, 9002, 'demo-v2', 9001, '2026-12-06 09:59:55', 'TIENDA');