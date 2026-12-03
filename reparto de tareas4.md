# Reparto de tareas 4 — MunaqFit

Fecha de corte: **3 de diciembre de 2026**. Plazo de trabajo: **cinco días**.

Este es el documento único de esta etapa para los cuatro integrantes. Explica qué está construido, qué entrega cada persona, dónde trabaja y cómo demuestra que terminó. Los repartos anteriores quedan como historial: para esta etapa prevalecen estos acuerdos, en particular Mercado Pago sandbox, bases locales separadas y los servicios actuales de Render y Vercel.

**La base común del integrante 1 está implementada, probada y desplegada. Eso no significa que los 27 pendientes estén terminados.** Los módulos nuevos descritos como pendientes o contratos futuros todavía deben desarrollarse.

## 1. Acuerdos que todos deben respetar

- Pagos digitales exclusivamente con **Mercado Pago sandbox**. No habilitar dinero real, volver a Izipay ni confirmar un pago desde el navegador.
- Invitado: nombre y celular peruano obligatorios; correo opcional. Crear una cuenta es voluntario. Al registrar una cuenta, el correo sí es obligatorio para iniciar sesión.
- Pedidos web: **recojo en tienda y pago sandbox antes de preparar**. Efectivo corresponde al flujo del personal, no es una nueva opción web.
- Tiempo de preparación configurable entre **1 y 180 minutos**. El pedido conserva el tiempo que recibió al crearse; la estimación empieza al confirmarse el pago.
- Fechas de negocio en `America/Lima`. Un `LocalDateTime` sin offset representa Lima; no convertir registros históricos ambiguos restando cinco horas a ciegas.
- Cada integrante usa su propia base local. `munaqfit` en TiDB corresponde al despliegue actual; no usarla para desarrollo ni pruebas destructivas. `munaqfit_staging` queda para ensayos controlados del integrador.
- **No crear proyectos o servicios nuevos en Render ni Vercel.** Probar localmente y desplegar los cambios verificados en los actuales.
- Nunca subir `.env`, `.staging.env`, contraseñas, tokens, firmas, datos personales reales ni enlaces privados de pago.
- Ramas del equipo: `feature/<modulo>`, `fix/<descripcion>` o `chore/<mantenimiento>`. Por ejemplo, `feature/interfaz-etapa4`, `feature/operacion-caja` y `feature/datos-etapa4`.
- Un archivo tiene un responsable. Los cambios que crucen módulos los integra el integrante 1; no editar archivos ajenos en paralelo.
- Los gráficos del informe y la presentación los prepara el integrante 1. Los compañeros entregan datos verificables y evidencias técnicas.

## 2. Integrante 1 — Noe: base común ya resuelta

### 2.1 Qué se hizo y dónde está

Las rutas de código de esta guía son relativas a la raíz del repositorio.

| Base resuelta | Implementación principal | Qué permite a los demás |
|---|---|---|
| Mercado Pago sandbox, Yape y tarjetas, enlace y QR público | `backend/src/main/java/com/munaqfit/backend/service/MercadoPagoCheckoutService.java`, `MercadoPagoGateway.java`, `CheckoutTransacciones.java`; `frontend/src/app/service/mercadopago.service.ts`, `pages/pago-publico/` | Conservar el cobro existente sin construir otra pasarela. |
| Reintentos sin nuevas ventas ni pagos duplicados, también en efectivo | `CheckoutTransacciones.java`, `EfectivoTransacciones.java`; tablas `solicitud_caja`, sesiones e intentos de pago | Añadir caja y comprobantes alrededor de una venta existente. |
| Compra como invitado y cuenta opcional de cliente separada del personal | `TiendaService.java`, `ClienteCuentaService.java`, `TiendaController.java`, `ClienteCuentaController.java`; `pages/tienda/`, `pages/tienda-cuenta/`, `service/tienda.service.ts` | Usar `cliente_cuenta.id` en beneficios sin inventar otra autenticación. |
| Recojo y seguimiento de preparación separado del pago | `PreparacionService.java`, `PreparacionController.java`, `dto/PreparacionDTO.java`; `pages/preparacion/`, `service/preparacion.service.ts` | Mostrar pedidos pagados en cola y avanzar hasta entrega. |
| Tiempo estimado configurable | `TiendaService.java`, `dto/TiendaDTO.java`, parámetro `PREPARACION_MINUTOS` | Mostrar una estimación consistente en tienda, preparación y seguimiento. |
| Refresh persistido, rotación, revocación y cierre de sesión | `SesionAuthService.java`, `model/SesionAuth.java`, filtros e interceptores existentes | Conservar sesiones y permisos sin reescribir el protocolo. |
| Webhook autenticado y conciliación del proveedor | `WebhookService.java`, `CheckoutMantenimiento.java`, `WebhookController.java`, `repository/WebhookBuzonRepository.java` | Recibir avisos sin depender de que el cliente mantenga abierta la pantalla. |
| Fechas de negocio en Lima | `config/HoraPeruConfig.java`, `config/JacksonConfig.java`, `frontend/src/app/shared/fecha-lima.pipe.ts` | Aplicar el mismo criterio a las pantallas antiguas y las nuevas. |
| Disponibilidad inicial de bebidas según receta | `TiendaService.disponibles()`, `pages/tienda/tienda.html`, `tienda.css` | El catálogo público ya bloquea cantidades no disponibles y muestra agotados en gris. |
| Contratos, ejemplos y aislamiento de pruebas | `contracts/bases.openapi.json`, `contracts/fixtures.json`, `contracts/coordinacion.json`, `scripts/exportar-contrato.ps1` | Construir pantallas con respuestas simuladas y probar sin producción. |
| Base de datos compartida del código | `backend/src/main/resources/db/migration/V18__bases_cliente_recojo_y_sesiones.sql` | Clientes, sesiones, contactos de recojo, preparación, solicitudes de caja y buzón de webhooks ya existen. |

Los nombres de servicios Java de la tabla, salvo donde se indica otra carpeta, pertenecen a `backend/src/main/java/com/munaqfit/backend/service/`.

**Estados que ya están fijados:**

```text
Pago/venta: PENDIENTE → PAGADO o CANCELADO
Preparación: NO_INICIADO → POR_PREPARAR → EN_PREPARACION → LISTO → ENTREGADO
```

`POR_PREPARAR` se alcanza al confirmar el pago. Un pedido histórico puede estar pagado y conservar `NO_INICIADO`: no colocarlo automáticamente en la cola actual. Conservar `DELIVERY` solo al leer ventas anteriores; los pedidos nuevos de recojo usan `RECOJO`.

### 2.2 Pruebas y despliegue comprobados

- **69 pruebas de backend y 52 de Angular aprobadas** en las verificaciones de cierre; compilación del backend y build del frontend comprobados.
- Probados invitado, pago público, rechazo y reintento, efectivo con vuelto, sesiones y preparación hasta entrega. La tienda pública y el pago se revisaron a 390 px; esto no sustituye corregir la navegación antigua.
- Webhook automático sandbox entregado con **HTTP 200**. El simulador manual quedó exitoso después de renovar la firma de prueba en Mercado Pago y actualizarla manualmente en Render.
- Pedido de regresión `PED-20261203-0006`: `PAGADO / ENTREGADO`, **un pago**, una entrada inicial a preparación y cuatro movimientos de salida de insumos. La simulación posterior no duplicó esos registros.
- Backend actual: <https://munaqfit-backend.onrender.com>. Frontend actual: <https://munaq-fit-rho.vercel.app>.
- V18 ensayada en la base aislada TiDB y desplegada en el servicio existente. V1 a V18 quedan congeladas.
- Evidencia detallada, sin secretos: [contracts/coordinacion.json](contracts/coordinacion.json).

No se implementaron todavía apertura/cierre de turno, ticket nuevo, descuentos de cumpleaños/décimo pedido, aceptación persistida de términos ni una auditoría general. La base de clientes y preparación facilita esas funciones, pero no las reemplaza.

### 2.3 Qué sigue haciendo el integrante 1

El entregable de base está cerrado. Durante estos cinco días el integrante 1 conserva la revisión de contratos, las conexiones a los archivos compartidos, la integración de PR, el despliegue final y las pruebas entre módulos. Conectará los resultados SQL del integrante 4 a servicios/pantallas cuando corresponda; esa conexión **es trabajo de integración pendiente**, no una función ya terminada.

La autonomía significa que todos pueden desarrollar y comprobar su paquete con el contrato y los datos de ejemplo. No significa que desaparezca la integración final entre una consulta SQL, una API y una pantalla.

## 3. Mapa de los 27 pendientes, sin duplicarlos

Cada fila tiene un responsable principal; los apoyos indican una conexión o revisión concreta, no dos implementaciones del mismo módulo.

| Nº | Pendiente original | Estado al entregar esta base | Responsable y cierre esperado |
|---|---|---|---|
| 1 | Enlace lateral al dashboard | Pendiente en navegación antigua | 2: llevar a `/dashboard`, respetando rol. |
| 2 | Navegación móvil | Pendiente en cabecera antigua | 2: menú usable a 390 px y con teclado. |
| 3 | Ubicación, redes, fotografías y nutrición | Parcial | 2: contenido y presentación; 4: datos verificables del catálogo. |
| 4 | Paquete inicial y CSS | Pendiente | 2: medir, reducir y conservar funcionamiento; no aumentar presupuestos para ocultar avisos. |
| 5 | Pantallas de gestión de insumos | Parcial, API existente | 2: completar CRUD con los contratos actuales. |
| 6 | Edición de usuarios y validaciones | Parcial; PUT existe, pero reutiliza DTO de creación | 2: interfaz; 3: DTO de actualización y validación. |
| 7 | Duplicados al reintentar un pago | Resuelto en la base sandbox y efectivo | 1; todos conservan idempotencia. |
| 8 | Validaciones y errores del servidor | Pendiente en módulos antiguos | 3: unificar y probar. |
| 9 | Invalidación de refresh y logout | Resuelto en la base | 1; conservar pruebas y protocolo. |
| 10 | Fuente única del IGV | Parcial; POS mantiene una constante | 3: contrato y cálculo; 2: consumo visual del POS. |
| 11 | Pruebas de integración | Base de pagos/sesiones/preparación cubierta; módulos nuevos pendientes | Cada autor prueba su módulo; 4 aporta escenarios y consultas de integridad; 1 ejecuta la regresión final. |
| 12 | Hora de Lima | Configuración común resuelta; revisión de vistas/datos antiguos pendiente | 1: base; 2: aplicar pipe donde falte; 4: diagnosticar históricos. |
| 13 | Recojo, tiempo y preparación | Flujo común resuelto | 1: base; 2: revisar textos restantes en Ventas y vistas antiguas. |
| 14 | Apertura y cierre de caja por turno | Pendiente | 3: módulo y pruebas, sección 6. |
| 15 | Ticket imprimible/descargable | Pendiente | 3: ticket HTML interno imprimible y consulta autorizada; 2: enlace de acceso desde Órdenes. |
| 16 | Historial de acciones administrativas | Pendiente | 4: persistencia y consultas; 1: conexión de escrituras/autorización en integración. |
| 17 | Costos y márgenes por bebida | Pendiente | 4: consultas de estimación; 1: exposición final si se necesita pantalla. |
| 18 | Accesibilidad y estados de carga | Parcial | 2: pantallas asignadas y navegación. |
| 19 | Arquitectura y tipos consistentes | Base nueva tipada; deuda antigua pendiente | 1: contratos comunes; 2: tipos Angular; 3: separar lógica de controladores administrativos. |
| 20 | Staging aislado | Acuerdo actualizado y preparación de aislamiento resueltos | 1: pruebas locales/bases aisladas; no crear otros despliegues cloud. |
| 21 | Indicadores y método de medición | Pendiente | 4: consultas/resultados medidos; 1: presentación y gráficos. |
| 22 | Webhooks Mercado Pago | Resuelto y verificado, automático y manual | 1; conservar firma y consulta al proveedor. |
| 23 | Términos y política de recojo/cancelación | Pendiente | 4: versión y aceptación persistida; 2: texto/checkbox; 1: conectar validación y guardado antes del pago. |
| 24 | Agotados según insumos | Resuelto inicialmente en tienda pública; extensión/revisión pendiente | 4: casos de stock y consulta de contraste; 2: consistencia en menú/POS; 1 conserva validación transaccional. |
| 25 | Cumpleaños y descuento del décimo pedido | Pendiente; cuenta y nacimiento opcional ya existen | 4: datos y elegibilidad; 1: canje/cálculo seguro en integración, antes de presentarlo como funcional. |
| 26 | Pedidos grandes: coordinar previamente | Pendiente | 3: reglas/configuración; 2: aviso y contacto según respuesta. |
| 27 | Pedido como invitado | Resuelto | 1: nombre/celular, correo opcional y cuenta voluntaria. |

## 4. Contratos existentes que se pueden consumir desde hoy

### 4.1 Endpoints de la base

Todas las rutas incluyen `/api`. Los ejemplos de archivo OpenAPI son de la **base del integrante 1**, no de toda la API administrativa ni de los módulos futuros.

| Método y ruta existentes | Acceso | Uso |
|---|---|---|
| `GET /api/public/tienda/catalogo` | Público | Bebidas, precio base, imagen, `disponible`, `cantidadDisponible`. |
| `GET /api/public/tienda/configuracion` | Público | `preparacionMinutos`, `igvTasa`, `zonaHoraria`, `sandbox`. |
| `POST /api/public/tienda/pedidos` | Público | Crear/recuperar pedido de invitado mediante `solicitudId`. |
| `POST /api/auth/cliente/registro` y `/api/auth/cliente/login` | Público | Cuenta de cliente y su sesión. |
| `POST /api/auth/cliente/refresh` | Refresh válido | Rotación de sesión de cliente. |
| `GET /api/cliente/perfil` | CLIENTE | Datos de su propia cuenta. |
| `GET /api/cliente/pedidos` y `POST /api/cliente/pedidos` | CLIENTE | Historial propio y compra con cuenta. |
| `POST /api/auth/refresh` y `POST /api/auth/logout` | Validación propia del protocolo | Rotación del personal y revocación; conservar cuerpos del controlador actual. |
| `POST /api/mercadopago/sesiones` | ADMIN / EMPLEADO | Iniciar cobro de caja con solicitud idempotente. |
| `GET /api/mercadopago/sesiones/{id}` | ADMIN / EMPLEADO | Consultar/conciliar sesión de caja autorizada. |
| `POST /api/mercadopago/sesiones/{id}/renovar` y `/cancelar` | ADMIN / EMPLEADO | Gestión de un cobro pendiente. |
| `GET /api/public/pagos/{token}` | Enlace público aleatorio | Consultar el pedido sin exponer el contacto del cliente. |
| `POST /api/public/pagos/{token}/pagar` y `/sincronizar` | Enlace público aleatorio | Pago sandbox y consulta del resultado. |
| `POST /api/empleado/ventas/efectivo` | ADMIN / EMPLEADO | Registrar venta y cobro atómicos con vuelto. |
| `GET /api/empleado/preparacion` | ADMIN / EMPLEADO | Cola de pedidos pagados. |
| `PUT /api/empleado/preparacion/{id}` | ADMIN / EMPLEADO | Transición con estado anterior esperado; conflicto devuelve 409. |
| `PUT /api/admin/configuracion/preparacion` | ADMIN | Cambiar minutos para pedidos nuevos. |
| `POST /api/mercadopago/webhook` | Firma válida de Mercado Pago | Entrada al buzón; no llamarlo como sustituto de un cobro. |

Ejemplo de invitado; los IDs de bebida se sustituyen por los de la base local:

```json
{
  "solicitudId": "314f8b04-d12b-4c71-bafb-31bfb797717b",
  "nombre": "Cliente de prueba",
  "celular": "999888777",
  "detalles": [{ "bebidaId": 1, "cantidad": 1 }]
}
```

Si la respuesta se pierde, reenviar **el mismo UUID y el mismo cuerpo**. No generar otro pedido automáticamente ni reutilizar un UUID para un carrito modificado. La respuesta es `CheckoutDTO.Sesion`; consultar sus campos en OpenAPI o `service/mercadopago.service.ts`.

Ejemplo de avance y configuración:

```json
{ "estadoAnterior": "POR_PREPARAR", "estado": "EN_PREPARACION" }
```

```json
{ "minutos": 15 }
```

Ejemplo de catálogo para desarrollo Angular:

```json
[
  { "id": 1, "nombre": "Atomic", "descripcion": "Prueba", "precio": 16,
    "imagenUrl": "", "categoria": "Bebidas", "disponible": true, "cantidadDisponible": 5 },
  { "id": 2, "nombre": "Agotada", "descripcion": "Prueba", "precio": 19,
    "imagenUrl": "", "categoria": "Bebidas", "disponible": false, "cantidadDisponible": 0 }
]
```

Los mocks solo se usan en pruebas o desarrollo. No devolver un éxito simulado como respuesta de producción ni sustituir los importes confirmados por el servidor.

### 4.2 Contratos de administración para el integrante 2

| Endpoint existente | Contrato a conservar |
|---|---|
| `GET /api/admin/inventario?pagina=0&tamano=20` | `PageResponse<InventarioProductoDTO>`; admite `busqueda`, `categoriaId`, `soloBajo`, `orden`. |
| `POST /api/admin/inventario/reabastecer` | `ReabastecimientoRequest`; respuesta actual de texto. No cambiar el stock con un PUT genérico como sustituto de reabastecer. |
| `GET/POST /api/productos`, `GET/PUT/DELETE /api/productos/{id}` | CRUD de insumos ADMIN; `ProductoRequestDTO` y `ProductoResponseDTO`. No confundir bebidas con insumos. |
| `GET/POST /api/admin/usuarios`, `PUT /api/admin/usuarios/{id}`, `DELETE /api/admin/usuarios/{id}` | Listado paginado, creación, edición e inactivación; `UsuarioDTO` sin contraseña en respuestas. |
| `PUT /api/admin/usuarios/{id}/rol` | `{ "rol": "ADMIN" }` o `EMPLEADO`; operación separada de editar datos básicos. |
| `GET /api/admin/proveedores` | Proveedores existentes; usar solo IDs válidos en un insumo. |
| `GET /api/admin/ventas` | Página de ventas con filtros existentes; base del acceso al ticket futuro. |

`PageResponse<T>` mantiene `contenido`, `pagina`, `tamano`, `totalElementos` y `totalPaginas`. Las páginas empiezan en cero.

Para edición de usuario, **contrato de trabajo del integrante 3**: mantener la ruta PUT y permitir omitir `password`; si se envía, debe cumplir 8–72 caracteres. `dni` conserva ocho dígitos; nombre 3–100 y correo válido hasta 100 caracteres. Los duplicados deben devolver 409 y un recurso inexistente 404. Este ajuste **no está implementado al corte**: hoy se reutiliza `UsuarioCreateRequest`, que exige contraseña. Angular puede probar la edición con una respuesta simulada hasta integrar el DTO nuevo.

## 5. Integrante 2 — Angular: interfaz completa y usable

**Entrega cerrada:** mejorar las pantallas existentes y presentar los módulos nuevos mediante sus contratos. No implementa reglas financieras ni modifica Spring/SQL.

### 5.1 Archivos asignados

- `frontend/src/app/layouts/sidebar/`, `layouts/navbar/`, `layouts/footer/`.
- `frontend/src/app/pages/home/`, `pages/menu/`, `pages/admin/inventario/`, `pages/admin/usuarios/`, `pages/admin/ordenes/`, `pages/ordenes/`, `pages/dashboard/`, `pages/admin/reportes/`.
- `frontend/src/app/service/admin.service.ts`, `service/producto.service.ts`, `models/admin.ts`, `models/producto.ts`, `models/venta.ts`.
- `frontend/src/app/pages/ventas/` para textos de recojo, IGV visual y aviso de pedido grande; preservar idempotencia y flujo de pago.
- `pages/tienda/` para presentación de términos y pedido grande; preservar recuperación de `solicitudId`. `pages/tienda-cuenta/` solo para presentación del beneficio cuando exista contrato integrado.
- `frontend/src/app/app.routes.ts` para lazy loading y rutas de sus pantallas; conservar guards y rutas públicas ya fijadas. `frontend/angular.json` solo para cambios justificados por medición.
- Componentes nuevos de caja y enlaces al ticket en archivos propios. Reutilizar `shared/`; no reescribir componentes compartidos ni autenticación para resolver un problema local de una pantalla.

### 5.2 Qué debe construir

1. Corregir dashboard lateral y navegación por rol. Menú móvil plegable, foco visible, cierre al navegar y sin desborde a 390 px.
2. Completar formularios de crear/editar insumos, proveedores asignados y estados de carga/error/vacío. Mantener unidades canónicas y no ofrecer modificaciones de stock sin movimiento de inventario.
3. Añadir edición de usuarios con contraseña opcional según el contrato futuro indicado. Mostrar mensajes del servidor; no mostrar éxito antes de recibirlo.
4. Completar contenido comprobado: enlaces reales y ubicación entregados por el negocio; fotografías y datos nutricionales autorizados. Si falta información, mostrarlo claramente; no inventarla.
5. Usar `FechaLimaPipe` donde falte, incluyendo Órdenes, y sustituir `any` de los modelos que toque. Carga ligada a solicitudes reales; eliminar temporizadores que finjan que terminó la carga.
6. Reducir imports iniciales con rutas diferidas y revisar CSS de inicio. Registrar peso antes/después; mantener presupuestos actuales salvo justificación revisada por el integrador.
7. Construir la vista de caja con los contratos futuros de sección 6, usando mocks de prueba mientras el backend se desarrolla. Añadir acceso al ticket desde Órdenes y mostrar los estados de caja sin interferir con el cobro existente.
8. Presentar términos versionados, aceptación explícita y avisos de pedido grande según sección 6/7. El checkbox por sí solo no completa la persistencia del punto 23.
9. Extender el tratamiento de agotados al menú/POS: gris + texto + botón deshabilitado. La validación definitiva sigue en el servidor y cubre el carrito completo.

### 5.3 Criterios de aceptación

- Admin y empleado conservan sus rutas y permisos; el cliente no entra al área del personal.
- A 390 px no hay desplazamiento horizontal ni cabecera que tape el contenido. El menú funciona con teclado y comunica su estado expandido.
- En formularios, campos inválidos muestran su motivo; al fallar la API se conserva la información para corregir/reintentar.
- Editar un usuario sin cambiar contraseña no exige introducirla y, tras integrar Spring, conserva el hash anterior.
- Los agotados no se pueden añadir; cantidad máxima y mensaje de conflicto no permiten sobreventa.
- IGV mostrado coincide con configuración/respuesta del servidor; nuevos pedidos usan RECOJO.
- Ticket accesible desde una venta pagada; caja muestra diferencia y estado usando respuestas del backend.
- Build aprobado; pruebas de los flujos modificados aprobadas; tabla de tamaños antes/después. No rebajar tests ni guards para conseguir un resultado verde.

## 6. Integrante 3 — Spring Boot: operación del negocio

**Entrega cerrada:** errores/validaciones administrativos, IGV consistente, caja mínima, ticket interno y regla para pedidos grandes. Los endpoints de 6.2 a 6.4 son **nuevos y pendientes**, no están incluidos todavía en `bases.openapi.json`.

### 6.1 Archivos y límites

Raíz Java: `backend/src/main/java/com/munaqfit/backend/`.

- Crear `controller/CajaTurnoController.java`, `service/CajaTurnoService.java`, `dto/CajaTurnoDTO.java`, `model/CajaTurno.java`, `repository/CajaTurnoRepository.java`.
- Crear `controller/TicketController.java`, `service/TicketService.java`, `dto/TicketDTO.java` y archivos propios de evaluación de pedidos grandes.
- Ajustar `controller/Admin/AdminUsuarioController.java`, nuevo `dto/UsuarioUpdateRequest.java` y servicio propio para sacar reglas del controlador; revisar validaciones de sus otros controladores administrativos.
- Ajustar `exception/GlobalExceptionHandler.java` conservando `{timestamp,status,message}` y códigos correctos; no exponer trazas, SQL o secretos. No cambiar el significado de los errores de checkout/sesiones.
- Añadir un servicio común de lectura de IGV para los módulos que necesite. Los cambios en `VentaService`, `CheckoutTransacciones`, `EfectivoTransacciones`, `TiendaService` o `SecurityConfig` se entregan como cambio acotado para que los revise e integre el integrante 1.
- Migración reservada **V19**, exclusiva de caja. Si hacen falta más versiones, el integrador las asigna; no usar las del integrante 4.
- Tests nuevos de caja, ticket, pedidos grandes y validaciones bajo `backend/src/test/java/com/munaqfit/backend/`.

### 6.2 Caja mínima: contrato futuro acordado para desarrollar en paralelo

Sin gastos, retiros, arqueos parciales, contabilidad ni varias cajas físicas. Un turno activo por empleado. ADMIN puede consultar todos; EMPLEADO solo su turno. El dueño siempre sale del JWT.

| Operación futura | Entrada | Salida mínima |
|---|---|---|
| `POST /api/empleado/caja/turnos` | `solicitudId` UUID, `efectivoInicial` decimal ≥ 0 | Turno abierto. Repetir misma solicitud no abre otro. |
| `GET /api/empleado/caja/turnos/actual` | Sin cuerpo | Turno actual o 204 si no existe. |
| `POST /api/empleado/caja/turnos/{id}/cerrar` | `solicitudId` UUID, `efectivoContado` decimal ≥ 0, `observacion` opcional hasta 255 | Turno cerrado con esperado, contado y diferencia. |
| `GET /api/admin/caja/turnos?pagina=0&tamano=20` | Filtros opcionales `desde`, `hasta`, `usuarioId` | `PageResponse<Turno>`; ADMIN. |

Ejemplo de apertura y respuesta de referencia para Angular:

```json
{ "solicitudId": "314f8b04-d12b-4c71-bafb-31bfb797717b", "efectivoInicial": 100.00 }
```

```json
{
  "id": 1, "usuarioId": 2, "estado": "ABIERTO", "abiertoEn": "2026-12-03T09:00:00",
  "cerradoEn": null, "efectivoInicial": 100.00, "ventasEfectivo": 18.88,
  "efectivoEsperado": 118.88, "efectivoContado": null, "diferencia": null
}
```

Efectivo esperado = inicial + suma de `venta.total`, unida a su único `pago` EFECTIVO/COMPLETADO, del empleado durante el intervalo del turno y con venta pagada. La entidad Pago no tiene columna `monto_total`; también se puede contrastar `monto_pagado - monto_cambio`. No sumar el dinero recibido antes del vuelto ni pagos Yape/tarjeta. Usar `pago.fecha_pago` en el intervalo `[abiertoEn, cerradoEn)` y evitar turnos superpuestos del mismo empleado.

Para esta entrega no se exige un turno abierto para poder usar el POS existente. El cierre guarda una instantánea calculada en transacción; coordinar el bloqueo con el cobro en efectivo mediante el integrante 1, para no perder un pago concurrente. Repetir un cierre devuelve el mismo resultado; no recalcula ni permite modificarlo. Un segundo turno activo u otro cuerpo con la misma solicitud devuelve 409.

Aceptación: apertura única incluso concurrente, importe negativo 400, turno ajeno 403, inexistente 404, diferencia `contado - esperado`, pagos digitales excluidos y cierre inmutable. Probar venta concurrente/cierre y repetición tras respuesta perdida.

### 6.3 Ticket interno: contrato futuro

`GET /api/empleado/ventas/{id}/ticket` devuelve JSON; ADMIN consulta las ventas y EMPLEADO únicamente las autorizadas a su usuario. Venta inexistente 404, impaga 409, venta ajena 403. No es público por conocer un ID.

```json
{
  "ventaId": 1, "numeroPedido": "PED-DEMO-0001", "fechaPago": "2026-12-03T09:10:00",
  "sandbox": true, "tipoPago": "YAPE", "numeroOperacion": "ORD-DEMO",
  "items": [{ "nombre": "Atomic", "cantidad": 1, "subtotal": 16.00 }],
  "subtotal": 16.00, "igvTasa": 0.18, "igv": 2.88, "total": 18.88
}
```

`GET /api/empleado/ventas/{id}/ticket/imprimir` devuelve HTML imprimible con los mismos permisos. El integrante 2 lo solicita con HttpClient autenticado y presenta la impresión; no pasar JWT por URL ni abrir una URL protegida esperando que adjunte el token automáticamente. Escapar los textos al generar HTML.

Leer importes y detalles históricos persistidos, no recalcular con precios/IGV de hoy. Mantener **“Sandbox / demostración — ticket interno, no comprobante tributario”**. Reimprimir no cobra, no descuenta stock ni crea otra venta. No implementar SUNAT ni facturación electrónica en este paquete.

### 6.4 Pedidos grandes: contrato futuro

`POST /api/public/tienda/evaluacion` recibe `{ "detalles": [{ "bebidaId": 1, "cantidad": 2 }] }`. Lee precios del servidor; no acepta total calculado por el cliente.

```json
{ "requiereCoordinacion": false, "mensaje": null, "contactoUrl": null, "cantidadTotal": 2 }
```

Si corresponde: `requiereCoordinacion=true`, mensaje **“Para pedidos grandes, comunícate con nosotros”** y un `contactoUrl` configurado por el negocio. Parámetros propuestos en `parametro`: `PEDIDO_GRANDE_CANTIDAD`, `PEDIDO_GRANDE_TOTAL` y `CONTACTO_PEDIDOS_URL`. Sin umbral configurado, la regla queda desactivada; no inventar un límite comercial ni un teléfono.

La regla activa se cumple al alcanzar o superar cualquiera de los umbrales configurados. El integrante 1 conectará la misma comprobación al alta del pedido antes de reservar stock; un carrito que exige coordinación devuelve 409 con el formato común. La consulta preventiva de Angular no reemplaza esa validación. Probar por debajo, igual y por encima del umbral, combinación de bebidas y cantidades inválidas.

### 6.5 Validaciones, arquitectura e IGV

- Actualizar usuario sin contraseña conserva el hash; contraseña nueva cumple 8–72 caracteres; duplicados 409, inexistente 404, entradas inválidas 400. No permitir modificar rol mediante el DTO de datos básicos.
- Sustituir respuestas de texto inconsistentes y `RuntimeException` genéricas de los módulos intervenidos por errores controlados. Mantener contratos exitosos existentes, salvo el ajuste de edición expresamente definido.
- IGV se lee de `parametro.codigo='IGV'` como fracción decimal. Mantener redondeo monetario del servidor y la instantánea histórica de cada venta. No reescribir ventas anteriores al cambiar la tasa.
- Entregar al integrante 1 los cambios de conexión al POS y servicios centrales; el integrante 2 consume `GET /api/public/tienda/configuracion` para la presentación. Probar una tasa local distinta para detectar constantes restantes.
- Tests con MySQL aislado; el proveedor de pagos se simula en tests automáticos. Documentar endpoints nuevos en Swagger.

## 7. Integrante 4 — Base de datos: integridad y evidencia

**Entrega cerrada de este integrante:** migraciones propuestas, consultas SQL ejecutables, datos ficticios y resultados de verificación. No modifica Angular, controladores, sesiones ni pagos. No necesita esperar a una pantalla: prueba contra su propia base migrada hasta V18.

**Importante:** una tabla de beneficios o términos no completa por sí sola el flujo de compra. El integrante 1 conectará servicios/validaciones; el integrante 2 presentará esos contratos. Hasta pasar esa prueba conjunta, los puntos 16, 23 y 25 seguirán parciales a nivel de sistema.

### 7.1 Archivos y versiones reservados

- Crear archivos SQL de consultas y verificación bajo `database/etapa4/`: `auditoria.sql`, `costos_margenes.sql`, `disponibilidad.sql`, `beneficios.sql`, `indicadores.sql`, `verificacion_integridad.sql` y `datos_prueba.sql`.
- Proponer **V20** para persistencia adicional de auditoría, términos y beneficios, y **V21** para índices/datos de catálogo necesarios. Ubicación: `backend/src/main/resources/db/migration/`. Revisar con el integrador antes de aplicar fuera de la base propia.
- V19 queda reservada al integrante 3. No editar V1–V18 ni usar `flyway repair`, `ddl-auto=update` o recrear producción para resolver un checksum.
- No modificar `database/schema.sql`/`seed.sql` antiguos como sustituto de una migración. Las instalaciones nuevas usan Flyway.
- SQL compatible con MySQL 8 y TiDB: separar creación de columnas y claves foráneas cuando TiDB lo requiera; comprobar constraints e índices por nombre.

### 7.2 Paquetes de datos y criterios de aceptación

| Paquete | Resultado concreto | Cómo se considera terminado |
|---|---|---|
| Auditoría (16) | Tabla propuesta `auditoria_evento`: ID de evento único, actor/tipo de actor, acción, entidad/ID, fecha, motivo y valores anterior/nuevo pertinentes. Consulta paginable por actor/fecha/entidad. | Insertar un evento ficticio y consultarlo; repetición del ID no duplica. No almacenar hashes de contraseña, tokens, firmas, tarjetas ni cuerpos completos de clientes. Integración de escritura pendiente del integrante 1. |
| Costos/márgenes (17) | Consulta por bebida: costo = suma de cantidad de receta × costo unitario del insumo, ingreso base sin IGV, margen estimado en soles y porcentaje. | Fixture con resultado calculado a mano y comparación SQL. Sin conversión oculta de unidades; costo faltante se informa como no calculable, no como margen del 100%. Es estimación actual, no utilidad histórica ni contabilidad. |
| Disponibilidad (24) | Consulta de contraste: mínimo del piso de stock/cantidad de cada insumo; sin receta válida, no disponible. | Casos con stock cero, cantidades fraccionarias, receta vacía y dos bebidas que comparten insumo. La suma del carrito debe contrastarse con la validación transaccional del servidor, no con límites individuales aislados. |
| Términos (23) | Proponer `terminos_version` y `aceptacion_terminos` ligada a `venta.id`, versión y fecha; aceptación única por venta/versión. | Dos versiones de prueba y consulta de qué versión aceptó cada pedido. No alterar aceptaciones históricas al publicar otra versión. Una venta nueva no puede presentarse como aceptada sin validación y escritura integradas. |
| Beneficios (25) | Consultas de cumpleaños y conteo de pedidos pagados por `cliente_cuenta.id`; propuesta de registro de canjes con clave única por cliente, beneficio y período/ciclo. | Invitados y cancelados no cuentan; un pedido pagado cuenta una sola vez; probar 9/10 pedidos, cumpleaños, fecha ausente y canje repetido. No usar el contador manual de visitas como prueba de compra pagada ni mezclarlo con `cliente_fidelidad` sin correspondencia explícita. |
| Catálogo (3) | Revisar recetas, unidades, costos y datos nutricionales; preparar actualización por IDs comprobados y archivos disponibles. | Consultas detectan datos faltantes y relaciones huérfanas. No inventar valores nutricionales, ubicación ni contactos. Los datos pendientes se identifican, no se ocultan con ceros. |
| Hora (12) | Diagnóstico de columnas/filas históricas y su origen horario. | Fechas nuevas coherentes con Lima. Entregar casos ambiguos para revisión; ninguna conversión masiva sin evidencia. |
| Indicadores (21) | Consultas/CSV de tiempo de registro/pago/preparación, pagos únicos y conflictos; índices con comparación de plan y tiempos cuando corresponda. | Indicar muestra, fecha, entorno, pasos y valores observados. Sin línea de base no afirmar una mejora porcentual; no presentar tiempos del sandbox como rendimiento de cobros reales. |
| Integridad y fixtures (11) | Escenarios ficticios reproducibles y SELECT de invariantes. | Detectar pagos duplicados, reservas no restituidas y entradas repetidas a preparación; verificar claves y relaciones sin borrar datos de otros entornos. |

Cumpleaños y décimo pedido requieren definir porcentaje/importe, vigencia, acumulación, canje y tratamiento del 29 de febrero. Preparar campos y consultas, pero dejar promociones desactivadas hasta que el negocio confirme esas condiciones. Ejemplos numéricos de pruebas no son una promoción aprobada.

### 7.3 Contrato de integración de sus resultados

Estos son contratos de trabajo **futuros** para que Angular pueda usar mocks; los expone y conecta el integrante 1 después de revisar SQL. El integrante 4 no debe crear controladores para adelantarse a esa conexión.

| Ruta futura / uso | Respuesta mínima acordada |
|---|---|
| `GET /api/public/tienda/terminos` | `{ "version": "demo-v1", "contenido": "Texto de demostracion", "vigenteDesde": "2026-12-03T09:00:00" }` |
| Extensión del cuerpo de alta de pedido | `terminosVersion` y `aceptaTerminos`; servidor verifica versión vigente y aceptación antes de crear pedido/cobro. No existen aún en `TiendaDTO.Pedido`. |
| `GET /api/cliente/beneficios` | `{ "pedidosPagados": 9, "restantesParaDecimo": 1, "cumpleaniosElegible": false, "descuentoDecimoElegible": false, "promocionesActivas": false }` |
| Consulta SQL de costos | Columnas `bebida_id`, `costo_estimado`, `precio_sin_igv`, `margen_estimado`, `margen_porcentaje`, `calculable`. |
| Consulta SQL de auditoría | ID, actor, acción, entidad, fecha Lima, motivo, anterior/nuevo sin secretos; accesible solo a ADMIN al exponerla. |

El servidor debe calcular elegibilidad, reservar/canjear beneficios y persistir el descuento dentro del flujo transaccional revisado. Un checkbox o un descuento calculado solo en Angular no completan estos pendientes. No cambiar el total de una sesión de Mercado Pago ya creada para aplicar una promoción después.

## 8. Cómo arrancar y trabajar sin esperas

### 8.1 Preparación local

1. Clonar el repositorio y partir de `main` actualizado. Crear la rama de su módulo antes de editar.
2. Java 17, Maven, Node 20/npm y MySQL 8. El integrante 2 puede empezar con fixtures/tests Angular aunque todavía no ejecute Spring.
3. Copiar `.env.example` a `.env` en su equipo y configurar la base propia, JWT local y CORS. No copiar `.env` de otro compañero ni subirlo. Spring importa `.env` desde la raíz al ejecutarse en `backend/`.
4. Crear una base vacía propia: por ejemplo `munaqfit_i2`, `munaqfit_i3` o `munaqfit_i4`. Flyway aplica el esquema; Hibernate debe permanecer en `validate`.
5. La suite de integración requiere **otra base desechable**, llamada exactamente `munaqfit_mp_sandbox_test`. No apuntar los tests a su base de trabajo ni al TiDB desplegado.

Backend, desde `backend/` y con las variables locales configuradas:

```powershell
mvn spring-boot:run
```

Frontend, desde `frontend/`:

```powershell
npm.cmd ci
npm.cmd start
```

Frontend local usa `http://localhost:8080/api` según `environments/environment.ts` y `core/api.ts`. Verificar que ninguna configuración pública de build lo esté redirigiendo al Render actual. No cambiar el dominio de producción para solucionar la ejecución local.

Los tests automáticos de pagos usan proveedor simulado y no requieren secretos reales. Para una prueba manual contra Mercado Pago, el integrante 1 configura credenciales del entorno Prueba por un canal privado. Nunca sustituirlas por credenciales de producción.

### 8.2 Validación de cada entrega

Backend, desde `backend/`, tras configurar usuario/contraseña de MySQL local:

```powershell
$env:MP_TEST_DATABASE_URL='jdbc:mysql://127.0.0.1:3306/munaqfit_mp_sandbox_test?useSSL=false&serverTimezone=America/Lima&allowPublicKeyRetrieval=true'
$env:SPRING_DATASOURCE_URL=$env:MP_TEST_DATABASE_URL
# SPRING_DATASOURCE_USERNAME y SPRING_DATASOURCE_PASSWORD: valores del equipo local.
mvn -B verify
```

Frontend, desde `frontend/`:

```powershell
npm.cmd run build
npm.cmd run test:ci
```

Si Karma necesita Edge en Windows, configurar `CHROME_BIN` con la ruta real instalada. Los comandos y herramientas de cobertura existentes están en [docs/pruebas.md](docs/pruebas.md); sus cifras históricas no sustituyen el registro actualizado de `contracts/coordinacion.json`.

Cada entrega incluye en el PR: archivos modificados, funciones terminadas, pruebas y resultados reales, pasos para comprobarla y limitaciones. Las capturas no deben contener secretos ni datos personales reales. No se exige crear otro Markdown por integrante.

### 8.3 Propiedad e integración

| Superficie | Responsable de edición | Regla |
|---|---|---|
| Angular y sus interfaces | 2 | Las conexiones a contratos futuros se prueban primero con mocks. No tocar tokens/interceptores para resolver permisos. |
| Caja/ticket/reglas administrativas Java + V19 | 3 | Escribir dentro del módulo propio. Entregar hooks a servicios centrales para revisión del 1. |
| SQL de etapa, propuestas V20/V21 y fixtures de datos | 4 | Probar en base propia; no ejecutar en producción. |
| Checkout, efectivo atómico, sesiones, preparación, configuración de seguridad | 1 | Mantener invariantes; integrar cambios acotados de los módulos nuevos. |
| Contratos exportados, CI, configuración Render/Vercel y versiones Flyway | 1 | Revisar cambios compatibles, regenerar OpenAPI cuando corresponda y desplegar una versión integrada. |

No asignar el mismo archivo a dos personas. Si una regla nueva afecta al alta del pedido, el autor entrega su servicio/SQL y el integrante 1 incorpora la llamada. El compañero puede probar su módulo por separado; la aceptación integral se verifica al unirlo.

## 9. Plan de cinco días y definición de terminado

La base inicial ya está entregada. El día 1 de este calendario es el primer día de trabajo de los tres compañeros; no implica prometer una fecha diferente a la acordada con el profesor.

| Día | Integrante 1 | Integrante 2 | Integrante 3 | Integrante 4 |
|---|---|---|---|---|
| 1 | Resolver dudas de contratos y revisar propuestas de esquema | Navegación, fixtures y formularios | DTO de usuario/errores y esquema V19 de caja | Modelo V20/V21, fixtures y consultas de contraste |
| 2 | Integrar cambios pequeños y revisar conexiones | Insumos, usuarios, contenido y fechas | Caja mínima y pruebas | Auditoría/términos/beneficios en base propia |
| 3 | Conectar módulos SQL y reglas sin romper checkout | Caja/ticket/avisos contra mocks y luego API | Ticket, pedidos grandes e IGV | Costos, disponibilidad, indicadores y verificación |
| 4 | Integración completa y pruebas entre módulos en local | Corregir UI, accesibilidad y tamaño | Corregir API y concurrencia | Ensayo de migraciones e integridad con versión integrada |
| 5 | Congelar funciones, desplegar en servicios actuales y preparar sustentación | Regresión visual y evidencia | Regresión funcional y evidencia | Resultados medidos y consultas finales |

**Cierre de cada paquete:** compila, pruebas pertinentes aprobadas, contrato respetado, permisos comprobados, migración ensayada cuando exista y revisión del integrador. Una implementación probada únicamente con mocks está terminada como desarrollo aislado, pero no como función integrada.

**Cierre del sistema:** compra invitada y con cuenta; rechazo y reintento del mismo pedido; un pago y un descuento de stock; pedido pagado hasta entrega; caja con vuelto y cierre; ticket reimprimible; usuarios/insumos; términos y beneficios solo si completaron su conexión; sesiones revocadas; móvil; evidencia del webhook. No llamar completo a un beneficio que solo tiene tabla/consulta.

Si el tiempo no alcanza, conservar el flujo de compra ya probado y registrar por número qué quedó parcial. No activar promociones sin reglas aprobadas ni eliminar verificaciones de seguridad para cerrar una demostración.

## 10. Qué debe recibir cada integrante al comenzar

- Este archivo único y la lista de tareas de su sección.
- `main` con la base del integrante 1, los contratos JSON y las pruebas existentes.
- Su rama y su base local, sin esperar acceso a producción.
- Endpoints existentes separados de las especificaciones futuras y fixtures suficientes para empezar.
- Un responsable de integración: el integrante 1. Los módulos nuevos se entregan mediante PR revisado; no se despliegan por separado ni se crean servicios cloud nuevos.

La evidencia final de la base y del simulador se publica junto con este documento. Las funciones pendientes de los integrantes 2, 3 y 4 se irán marcando con resultados comprobados al integrarse, conservando la numeración de los 27 puntos.
