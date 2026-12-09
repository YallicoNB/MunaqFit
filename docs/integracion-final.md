# Integración de la entrega final — 8 de diciembre de 2026

Se reúnen las entregas sobre la base funcional `ee926f1`, conservando además el trabajo local de calidad en `d53c9d1`. La rama de integración es `integracion/entrega-final-equipo`.

| Integrante | Rama recibida | Revisión incorporada |
|---|---|---|
| 2, Angular | `feature/interfaz-etapa4` | `5d8b671` |
| 3, Spring Boot | `parte-4/estudiante-3-mrrqn` | `d36cdf3` |
| 4, base de datos | `p4-base-datos` | `f39f99c` |

## Comportamiento integrado

- Navegación y rutas, menú móvil, pantallas de insumos y edición de usuarios, fechas de Lima y carga diferida de gráficos.
- Apertura y cierre de caja por empleado, con UUID para reintentos, efectivo esperado, conteo y diferencia. Los cobros nuevos guardan `pago.caja_turno_id`: no se agrupan por intervalos de segundos. Los pagos anteriores conservan este campo nulo y no se asignan arbitrariamente a turnos nuevos. Se permite cobrar sin abrir turno; esos pagos no forman parte de un cierre.
- Cobro y cierre se coordinan mediante bloqueo del empleado, lectura actual del turno y transacciones de caja con `READ_COMMITTED`. Una prueba con Tomcat real mantiene un cobro abierto mientras el cierre espera y comprueba el importe y el turno siguiente.
- Ticket interno HTML imprimible, precios históricos, escape HTML y permisos por empleado/administrador. No es una boleta ni un comprobante SUNAT.
- Fuente de IGV compartida en `IgvService`, utilizada en ventas, tienda y evaluación de pedidos grandes.
- Edición de datos del insumo sin reemplazar stock, unidad, reposición o caducidad. Los movimientos de inventario siguen siendo el mecanismo de modificación de existencias. Se conserva la regresión para editar el mismo proveedor sin duplicar su relación.
- Auditoría transaccional de altas, cambios y bajas de usuarios, insumos y proveedores. `GET /api/admin/auditoria?pagina=0&tamano=20` es exclusivo de ADMIN. Registra actor, acción, entidad y fecha; no guarda contraseñas, tokens ni cuerpos HTTP. No se presenta como auditoría retrospectiva ni como registro de todas las rutas del sistema.
- Condiciones de pedido versionadas y aceptación por venta. Se exige aceptar la versión vigente antes de reservar; reenviar el mismo pedido devuelve la misma venta y no duplica aceptaciones, aunque después cambie la versión.

## Reglas comerciales aprobadas

Todo continúa exclusivamente en sandbox; no hay cobros de dinero real.

| Regla | Aplicación |
|---|---|
| Cumpleaños | 30 % del subtotal, en la fecha registrada, una vez al año por cuenta. Para 29 de febrero se usa 28 de febrero en años no bisiestos. |
| Décima compra | 25 % del subtotal cuando la cuenta lleva nueve compras pagadas del ciclo. Se vuelve a habilitar en el siguiente ciclo de diez. |
| Coincidencia | No se suman: se selecciona el mayor beneficio disponible. |
| Invitado | Puede comprar con nombre y celular; correo opcional. Los beneficios requieren cuenta. |
| Pedido grande | Desde 19 bebidas exige coordinación en `https://www.instagram.com/munaq.fit/`. |

El servidor determina precio, descuento, IGV y total. `venta.subtotal` es la base neta; `subtotal + descuento` reconstruye la base anterior al descuento. Las líneas conservan sus precios originales. El total confirmado y el descuento se muestran en la página de pago.

Los canjes se reservan en la transacción del pedido y se aplican al confirmar su pago. La cancelación o vencimiento de un pedido sin pago pendiente libera la reserva. Un rechazo permite reintentar el mismo pedido sin recalcular su importe. La restricción única de cuenta/beneficio/período impide repetir el canje.

Las condiciones `sandbox-v1` explican recojo, tiempo estimado desde la aprobación, cancelación y uso de beneficios. Son condiciones de demostración; una operación futura con dinero real necesita revisar su política comercial.

## Base de datos y despliegue

Flyway incorpora V19–V23. Se conservan sin editar las migraciones recibidas V19, V20 y V21; V22 asocia pago y turno, y V23 añade los importes de descuento y configura las reglas aprobadas. Los archivos de `database/etapa4` son consultas y fixtures manuales, no migraciones automáticas. **Los fixtures no se ejecutan en producción.**

Se corrigieron los enums de los fixtures y la consulta de márgenes: el catálogo guarda precio base sin IGV y el parámetro vigente se llama `IGV`. Costos, indicadores y consultas de integridad se entregan como SQL; no equivalen a nuevas pantallas ni a mediciones de rentabilidad histórica.

Se creó fuera de Git un respaldo consistente de las 23 tablas de TiDB, con SHA-256. Se verificó su restauración local y el arranque de una copia migrada, que tiene 29 tablas. Se conservaron los conteos originales y se añadieron los dos parámetros comerciales previstos. El respaldo contiene datos privados y no debe adjuntarse a un PR.

Se usan los servicios existentes:

- Frontend: <https://munaq-fit-rho.vercel.app>
- Backend: <https://munaqfit-backend.onrender.com>
- Base: TiDB actual, esquema `munaqfit`.
- Mercado Pago: credenciales y webhook sandbox existentes.

No se necesita crear proyectos nuevos ni regenerar credenciales. La integración en `main` puede activar los despliegues automáticos; comprobar ambos hasta su finalización y revisar `/actuator/health`, catálogo, condiciones y permisos después del arranque.

## Verificación reproducible

Se ejecutaron los siete scripts SQL del integrante 4 dentro de una transaccion local revertida, sin errores.

Las cifras medidas se registran en `evidencias/integracion-final-2026-12-08.json` y los reportes HTML se regeneran localmente. El umbral de líneas se mantiene en 80 % para ambos componentes.

1. Configurar `MP_TEST_DATABASE_URL`, `SPRING_DATASOURCE_URL`, usuario y contraseña exclusivamente para una base local cuyo nombre contenga `munaqfit_mp_sandbox_test`. Usar Java 17 y ejecutar `mvn -B clean verify` desde `backend`.
2. Desde `frontend`, ejecutar `npm run test:coverage` con Chrome o Edge headless y `npm run build`.
3. Iniciar la API local contra esa base aislada; ejecutar desde la raíz `npx --yes newman@6.2.1 run postman/MunaqFit.postman_collection.json --env-var baseUrl=http://127.0.0.1:8081`.
4. Para revisar Angular local, definir `MUNAQFIT_API_URL=http://localhost:8081/api` y ejecutar `npm start`. No apuntar las pruebas de escritura a la API desplegada.

Las pruebas de pagos simulan respuestas del proveedor; Newman comprueba contratos HTTP y no cobra en Mercado Pago. El recorrido manual local verifica invitado, aceptación de condiciones, resumen y enlace de pago, y la tienda a 390 px.

## Recuperación

Se conserva la rama local `respaldo/preintegracion-20261208` y el respaldo del trabajo previo. Si aparece una regresión tras publicar, identificar primero el cambio y los logs; preferir una corrección pequeña con una prueba de regresión. Si se necesita retirar la integración, usar un commit de reversión del merge y comprobar la compatibilidad del código anterior con el esquema actualizado antes de desplegarlo.

No usar `reset --hard`, force push, `flyway repair`, borrar tablas ni modificar migraciones aplicadas para ocultar un error. Restaurar la base sólo con una decisión explícita, preservando también las operaciones posteriores al respaldo.

## Límites de la entrega

Los porcentajes de cobertura no certifican ausencia absoluta de errores. Permanecen los avisos CommonJS de `qrcode` y `dijkstrajs`; el build completa y no aumenta los presupuestos para ocultarlos. La información comercial que el equipo no haya verificado —ubicación, redes adicionales, fotografías y nutrición— requiere contenido real. Las pruebas sandbox no habilitan pagos reales ni emisión tributaria.
