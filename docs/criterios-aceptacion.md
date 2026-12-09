# Criterios de aceptación

Mapa de referencia **REQ → implementación → prueba**. La columna de prueba
recoge referencias del proyecto; las comprobaciones ejecutadas en esta ampliación
y su alcance se detallan después de la tabla y en `docs/pruebas.md`.

| REQ | Historia | Backend | Frontend | Prueba |
|:--|:--|:--|:--|:--|
| REQ-001 | Login | `POST /api/auth/login` | `/login` | Postman: login 200/401 |
| REQ-002 | Logout | `POST /api/auth/logout` + limpieza local | menú de cuenta | `Token.cerrarSesion` |
| REQ-003 | Bloqueo por intentos | `AuthService` | mensaje de error | unitaria AuthService |
| REQ-004 | Recuperar contraseña | `/forgot-password`, `/reset-password` | `/forgot-password`, `/reset-password` | Postman + unitarias Forgot/Reset |
| REQ-005 | Roles | `SecurityConfig` + `@PreAuthorize` | `roleGuard` | 403 en admin |
| REQ-006 | Crear empleado | `POST /api/admin/usuarios` | `/admin/usuarios` | Postman |
| REQ-007 | Listar/buscar usuarios | `GET /api/admin/usuarios` paginado | tabla + filtros | Postman paginación |
| REQ-008 | Inactivar usuario | `DELETE /api/admin/usuarios/{id}` | botón Inactivar | Postman |
| REQ-010 | Ver menú | `GET /api/empleado/menu/bebidas` | `/menu` | navegador |
| REQ-011 | Ver receta | `GET /api/empleado/menu/receta/{id}` | modal receta | Postman |
| REQ-012 | POS | `POST /api/empleado/ventas/registrar` | `/ventas` | E2E manual |
| REQ-013 | Cobrar/vuelto | `POST /api/empleado/ventas/pago` | modal cobro | unitaria PagoService |
| REQ-014 | Órdenes del empleado | `GET /api/empleado/ordenes/historial` | `/ordenes` | Postman |
| REQ-015 | Órdenes admin | `GET /api/admin/ventas` paginado | `/admin/ordenes` | Postman |
| REQ-016 | Detalle de orden | `GET /api/empleado/ordenes/{id}/detalle` | modal detalle | 403 orden ajena |
| REQ-017 | Receta en menú | `recetaDe` | modal | navegador |
| REQ-018 | Info nutricional | campos `Bebida` | `/menu` | navegador |
| REQ-019/020 | Inventario/reabastecer | `GET /api/admin/inventario`, `POST /reabastecer` | `/admin/inventario` | unitaria InventarioService |
| REQ-021 | Alertas stock | SSE `/api/alertas/stock` | toast global | conexión SSE |
| REQ-022 | Kardex | `GET /api/admin/reportes/kardex` | `/admin/kardex` | Postman |
| REQ-023/024/025 | Fidelización | `/api/empleado/fidelidad/**` | POS | Postman/unitarias |
| REQ-026 | Proveedores | CRUD `/api/admin/proveedores` | `/admin/proveedores` | Postman + unitaria Proveedores |
| REQ-029/030/032 | Reportes | `/api/admin/reportes/**` | `/admin/reportes` | navegador + CSV |
| REQ-031 | Stock bajo | `GET /api/admin/inventario/bajo` | alertas | Postman |
| REQ-033 | Paginación | `PageResponse` | tablas | Postman |
| REQ-034 | Rate limit | `RateLimitFilter` | — | 11 logins → 429 |
| REQ-035 | Refresh token | `/api/auth/refresh` | interceptor | unitaria Token/Interceptor |
| REQ-036 | Sanitización | `Sanitizacion` | — | unitaria |
| REQ-037 | Swagger | springdoc | — | `/v3/api-docs` |
| REQ-038 | SSE | `AlertaSseController` | `AlertaSseService` | conexión |
| REQ-039 | Mercado Pago sandbox | `MercadoPagoController/CheckoutService/Gateway` | enlace y QR público, Yape y tarjeta | integración MySQL, SDK simulado y prueba manual contra sandbox |

## Criterios de aceptación comprobados para calidad (08/12/2026)

| Caso | Resultado exigido | Evidencia automatizada |
|:--|:--|:--|
| Acceso por rol | Visitante sin token: 401; empleado autenticado en admin: 403; su sesión sigue válida | `SeguridadHttpIntegrationTest.empleadoAutenticadoRecibe403SinPerderSuSesion` y colección Newman |
| Cierre de sesión | Access y refresh dejan de autorizar después de logout | `SeguridadHttpIntegrationTest.logoutRevocaAccessYRefreshEnPeticionesHttpReales` |
| Edición de insumos | Mantener proveedor permite editar, conserva una sola relación y persiste precio/principal | `AdministracionIntegrationTest.crudInsumoConservaUnidadCostosYProveedor` |
| Reposición | Aumenta stock y deja movimiento consultable en Kardex y CSV | `AdministracionIntegrationTest.reposicionSeReflejaEnStockKardexYExportacion` |
| Pago idempotente | Reintentar creación o reconciliar simultáneamente no duplica venta, pago ni descuento de stock | `CheckoutSandboxIntegrationTest` (MySQL real y proveedor simulado) |
| Error recuperable en caja | Evita doble envío y conserva identificador ante respuesta perdida | `ventas-operacion.spec.ts` |
| Preparación | Solo ofrece el estado siguiente; impide doble avance y se recupera del fallo de consulta | `preparacion.spec.ts` |
| Formularios de inventario | Rechaza cantidades inválidas; conserva formulario ante error | `inventario.spec.ts` |
| Umbral de líneas | Mínimo 80 % en JaCoCo y Karma; ramas se reportan aparte | `mvn clean verify`, `npm run test:coverage` |

Estas evidencias validan los casos enumerados, sin dar por terminados los pendientes
del reparto del grupo. Los pagos automatizados usan respuestas simuladas de la
pasarela; la colección HTTP no sustituye una prueba de navegador ni una nueva prueba
externa contra Mercado Pago. La ejecución local tampoco acredita un despliegue.

## Criterio de "terminado" por tarea

- [ ] Compila backend y frontend.
- [ ] Migraciones Flyway aplicadas en el entorno validado.
- [ ] Endpoint documentado en Swagger.
- [ ] Pantalla con estados cargando/error/vacío, cuando corresponda.
- [ ] Validación en cliente y servidor.
- [ ] Prueba manual o automatizada asociada.
- [ ] Sin secretos en los archivos que se entregan.

Lista para completar por cada tarea, no una declaración global de que todo el
sistema cumple ya todos los puntos.
