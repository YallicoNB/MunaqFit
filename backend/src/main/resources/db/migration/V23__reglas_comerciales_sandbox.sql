-- Configuración aprobada por el responsable del proyecto. No habilita cobros reales.
ALTER TABLE venta ADD COLUMN descuento DECIMAL(12,2) NOT NULL DEFAULT 0.00;
ALTER TABLE venta ADD COLUMN beneficio_codigo VARCHAR(40) NULL;

UPDATE beneficio_regla SET valor_descuento=30,activo=1,acumulable=0,actualizado_en=CURRENT_TIMESTAMP WHERE codigo='CUMPLEANIOS';
UPDATE beneficio_regla SET valor_descuento=25,umbral_pedidos=10,activo=1,acumulable=0,actualizado_en=CURRENT_TIMESTAMP WHERE codigo='DECIMO_PEDIDO';
INSERT INTO parametro(codigo,nombre,valor,descripcion) VALUES('PEDIDO_GRANDE_CANTIDAD','Cantidad para coordinar pedido','19','Coordinar desde 19 bebidas')
ON DUPLICATE KEY UPDATE valor='19';
INSERT INTO parametro(codigo,nombre,valor,descripcion) VALUES('CONTACTO_PEDIDOS_URL','Contacto para pedidos','https://www.instagram.com/munaq.fit/','Contacto para pedidos grandes')
ON DUPLICATE KEY UPDATE valor='https://www.instagram.com/munaq.fit/';
UPDATE parametro SET valor='0' WHERE codigo='PEDIDO_GRANDE_TOTAL';

INSERT INTO terminos_version(version,titulo,contenido,vigente_desde,activo,creado_en)
VALUES('sandbox-v1','Condiciones de pedidos de prueba y recojo',
'MunaqFit funciona exclusivamente en modo sandbox: los pagos son simulados y no se mueve dinero real. Los pedidos de esta demostración no generan una obligación de entrega ni un comprobante tributario.
Modalidad: recojo en tienda. El tiempo indicado es estimado y comienza cuando se aprueba el pago; consulta el estado del pedido antes de recogerlo. Verifica nombre, celular y bebidas antes de confirmar. No se realizan envíos a domicilio.
Los pedidos pendientes y sin un pago en proceso pueden cancelarse desde caja o vencer automáticamente. Un intento pendiente debe verificarse antes de pagar otra vez. El sistema no permite cancelar automáticamente un pedido ya pagado; coordina cualquier incidencia con MunaqFit. No existe un reembolso monetario en este entorno de prueba.
Para más de 18 bebidas, coordina previamente en https://www.instagram.com/munaq.fit/.
Los beneficios requieren una cuenta registrada: 30 % por cumpleaños, una vez al año en la fecha registrada (28 de febrero para nacidos el 29 en años no bisiestos), y 25 % en la décima compra de cada ciclo de diez compras pagadas. Los descuentos se aplican al subtotal antes del IGV, no se acumulan y se utiliza el mayor disponible. Los pedidos cancelados no consumen el beneficio. El precio final se confirma en la página de pago.
Al continuar aceptas estas condiciones para la versión indicada. Una futura operación con dinero real requerirá condiciones comerciales y de atención al consumidor actualizadas.',
'2026-12-08 00:00:00',1,CURRENT_TIMESTAMP);
