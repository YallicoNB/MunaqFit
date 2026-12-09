# Pruebas y calidad

Punto **3.12** de la rúbrica.

## 1. Estrategia

| Nivel | Backend | Frontend |
|:--|:--|:--|
| Unitarias | JUnit 5 + Mockito (servicios y utilidades) | Jasmine + Karma (servicios, guards, interceptor, componentes) |
| Integración | `@SpringBootTest` + MockMvc y servidor Tomcat real + MySQL 8 aislado | TestBed + `provideHttpClientTesting` (HTTP simulado) |
| Contrato / humo HTTP | Colección Postman ejecutable con Newman | No sustituye un E2E de navegador |
| Cobertura | JaCoCo (`target/site/jacoco`) | Karma coverage (`coverage/`) |

## 2. Comandos

### Mercado Pago sandbox

Las pruebas automáticas de pago no llaman al proveedor: simulan sus respuestas y
verifican ventas, pagos y movimientos de stock contra MySQL. Para habilitar la suite
de integración, usar exclusivamente una base aislada cuyo nombre sea
`munaqfit_mp_sandbox_test` y ejecutar desde `backend/`:

```powershell
$env:MP_TEST_DATABASE_URL='jdbc:mysql://127.0.0.1:3306/munaqfit_mp_sandbox_test?useSSL=false&serverTimezone=America/Lima&allowPublicKeyRetrieval=true'
$env:SPRING_DATASOURCE_URL=$env:MP_TEST_DATABASE_URL
# Configurar SPRING_DATASOURCE_USERNAME y SPRING_DATASOURCE_PASSWORD locales.
mvn test
```

CI crea esa base y habilita la suite sin credenciales reales de Mercado Pago.
Para reproducir el porcentaje completo en local es necesario definir esas variables:
sin `MP_TEST_DATABASE_URL` se omiten las pruebas de integración y puede fallar el
umbral de cobertura. No reducir el umbral para ocultar esa omisión.
Se comprueban: creación idempotente, pago único, recuperación de respuesta perdida,
rechazo y reintento, cuotas, permisos, bloqueo de confirmación manual, renovación de
enlace y cancelación con restitución de stock una sola vez. El frontend verifica el
contrato del Brick, recuperación de pagos y acceso público sin tokens de caja.
Una prueba con transacciones reales y dos peticiones simultáneas verifica que caja y
cliente pueden conciliar el mismo intento sin duplicar pagos ni devolver errores por
una entidad antigua conservada por OpenEntityManagerInView.

Prueba manual con los servidores locales y las credenciales de Prueba en `.env`:

1. En Ventas, agregar una bebida, elegir mesa y cobrar con Yape o Tarjeta.
2. Abrir el enlace del QR. No requiere cuenta ni login; debe mostrar SANDBOX.
3. Yape: celular `111111113` para saldo insuficiente y `111111111` para aprobado;
   código ficticio `123456` y correo `test_payer@example.com`.
4. Tarjeta: Mastercard `5031755734530604`, vencimiento `11/30`, CVV `123`, DNI
   `12345678`, correo `test_payer@example.com`. Usar `FUND` como titular para
   rechazo y `APRO` para aprobación. Esperar la carga de cuotas y elegir una.
5. Tras rechazo, reintentar en el mismo pedido. Tras aprobación, recargar ambas
   pantallas y comprobar PAGADO sin un segundo cargo ni otro descuento de insumos.

Referencias oficiales: [tarjetas y contrato del Brick](https://www.mercadopago.com.pe/developers/es/docs/checkout-api-orders/payment-integration/websites/cards)
y [pruebas de integración](https://www.mercadopago.com.pe/developers/es/docs/checkout-api-orders/integration-test/introduction).

```bash
# Backend
cd backend
mvn test                 # unitarias + integración local
mvn clean verify         # tests + JaCoCo desde cero + minimo 80% de lineas

# Frontend
cd frontend
npm run test             # modo watch
npm run test:ci          # una pasada + ChromeHeadless
npm run test:coverage    # cobertura
```

> **Windows:** si Chrome falla al iniciar Karma con
> `Invalid file descriptor to ICU data`, apunta Karma a Edge (Chromium):
>
> ```powershell
> $env:CHROME_BIN='C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe'
> npm run test:ci
> ```

## 3. Casos mínimos

### Resultado de la ampliación del 08/12/2026

- Antes de ampliar: backend **69 pruebas**, **54,95 %** de líneas; frontend
  **52 pruebas**, **63,24 %** de líneas. Se midieron de nuevo; las capturas
  anteriores del informe pertenecían a otra versión del código.
- El resultado final reproducible se registra en `docs/evidencias/calidad-2026-12-08.json`.
- Backend: **97 pruebas**, 0 fallos y 0 omitidas; **87,05 % de líneas**
  (1633/1876), **84,17 % de instrucciones** y **60,63 % de ramas**.
- Frontend: **100 pruebas**, 0 fallos; **81,90 % de líneas** (824/1006),
  **78,69 % de sentencias**, **78,15 % de funciones** y **68,25 % de ramas**.
  El reporte incluye **35 archivos instrumentados**.
- Newman: **22 solicitudes y 30 aserciones**, 0 fallos. No acredita una nueva
  prueba externa de pago ni un E2E de navegador.
- Cobertura JaCoCo: `backend/target/site/jacoco/index.html`.
- Cobertura Karma: `frontend/coverage/frontend/index.html`.
- Postman: `postman/MunaqFit.postman_collection.json`.

El mínimo automatizado es **80 % de líneas**, tanto en Maven como en Karma.
No se añadieron exclusiones para ocultar código sin cubrir. JaCoCo mide el conjunto
de clases compiladas; Angular instrumenta los archivos alcanzados por las pruebas,
por lo que su total no equivale a todos los archivos del frontend. Las ramas se
publican por separado y no tienen un mínimo de 80 %. Una cobertura alta no demuestra
ausencia de errores ni que todos los pendientes del proyecto estén terminados.

### Backend
- `JwtTokenProvider`: genera access/refresh, detecta el tipo, rechaza expirados.
- `AuthService`: login correcto, contraseña incorrecta, cuenta inactiva,
  bloqueo por intentos, refresh válido/inválido.
- `Sanitizacion`: quita HTML/JS, normaliza DNI/email/teléfono.
- `PagoService`: efectivo con vuelto, digital sin vuelto, venta ya pagada.
- `InventarioService`: reabastecimiento suma stock, registra kardex y actualiza
  `ultimaReposicion`.
- `ProductoService`: crea/actualiza con proveedores y sanitiza el nombre.
- `PageResponse` / `Ordenamiento`: contrato y whitelist.

### Frontend
- `Token`: guarda/limpia sesión, access vencido + refresh válido.
- `AuthInterceptor`: 401 → refresh → reintento; refresh fallido → logout.
- `authGuard` / `roleGuard`: sesión y roles.
- `Card`: muestra `imagenUrl`, fallback sin foto y fallback por error.
- `Login`: formulario inválido no llama al servicio; válido sí.
- `Proveedores`: RUC de 11 dígitos, teléfono opcional de 9, normalización de
  espacios y conservación de estado/dirección/tipo de contrato al editar.
- `ForgotPassword`: correo obligatorio y con formato; envía sin espacios.
- `ResetPassword`: mínimo 8 caracteres, contraseñas coincidentes y navegación
  al login tras el cambio.
- Contratos HTTP: filtros, cuerpos, rutas y errores de administración, reportes,
  insumos, preparación, autenticación y Mercado Pago, sin tráfico externo.
- SDK Mercado Pago: carga compartida, recuperación tras fallo y ausencia del SDK.
- Ventas: carrito, vuelto, bloqueo de doble envío, recuperación de sesión,
  idempotencia ante respuesta perdida, renovación y cancelación.
- Preparación: consulta periódica, recuperación de red, transiciones, bloqueo de
  solicitudes simultáneas y tiempo configurable.
- Inventario: límites de stock, paginación, validación de reposición,
  confirmaciones y errores sin cerrar el formulario.

### Regresiones verificadas

- Editar un insumo conservando proveedor: eliminación de huérfanos y `flush`
  antes de reconstruir la relación, manteniendo la transacción. La prueba
  comprueba un único vínculo y la persistencia del nuevo precio y principal.
- Empleado con sesión válida en rutas de administrador: respuesta JSON **403**,
  sin redistribuir a `/error` y convertirla en **401**. La prueba usa Tomcat real,
  comprueba la sesión antes y después y distingue al visitante sin token (**401**).
- Logout: en peticiones HTTP reales se invalidan access y refresh.

## 4. Colección Postman sin instalar Postman

Colección: `postman/MunaqFit.postman_collection.json`.

Variables:
- `baseUrl` = `http://localhost:8080`
- `token`, `refreshToken`, `empleadoToken`

Carpetas:
1. Auth (login, refresh, validar-token)
2. Admin (usuarios paginado, inventario, ventas, kardex)
3. Empleado (menú, recetas, historial)
4. Seguridad (403 empleado en admin, refresh como access → 401)
5. Integraciones (configuración Mercado Pago sandbox y tiempo de recojo público)
6. Cierre de sesiones y rechazo del access revocado

Con la API local en `127.0.0.1:8081`, configurada explícitamente contra
`munaqfit_mp_sandbox_test`, ejecutar desde la raíz del repositorio:

```powershell
npx.cmd --yes newman@6.2.1 run postman/MunaqFit.postman_collection.json --env-var baseUrl=http://127.0.0.1:8081
```

En Linux/macOS usar `npx` en lugar de `npx.cmd`. Es gratuito y no requiere cuenta
ni instalar la aplicación Postman. Newman se descarga mediante npm en la primera
ejecución. La colección rechaza hosts externos; aun así, **comprobar primero que
la instancia local usa la base aislada**. Registra una venta en efectivo ficticia
y cambia sus existencias locales; repetirla genera otra venta local.

Las dos solicitudes antiguas de Izipay se sustituyeron. La colección verifica
configuración sandbox y contrato HTTP; **no realiza un cobro contra Mercado Pago**.
Las respuestas de la pasarela se simulan en las pruebas automáticas de integración.
No publicar reportes JSON completos de Newman: contienen tokens de las sesiones.

## 5. CI

`.github/workflows/ci.yml` ejecuta en cada push/PR:
- Backend con MySQL 8 service: `mvn -B verify`.
- Frontend: `npm ci`, `npm run build`, `npm run test:coverage`.
- Publica reportes de cobertura como artefactos.

Los umbrales hacen fallar la verificación si las líneas bajan del 80 %.
El flujo se activa en pushes a `main`/`integracion-local` y PR dirigidos a `main`;
la comprobación local no significa que ya se haya ejecutado GitHub Actions.

## 6. Criterios de aceptación

Ver `docs/criterios-aceptacion.md` (mapa REQ → endpoint/UI/prueba).

## 7. Cómo actualizar las imágenes del capítulo 3.12

No hace falta editar los porcentajes de las imágenes: reemplazarlas por capturas
de los resultados recién generados. No se modificó el archivo Word.
También se guardaron resúmenes de consola sin tokens en
`docs/evidencias/backend-ejecucion.txt`, `frontend-ejecucion.txt` y
`newman-ejecucion.txt`; pueden abrirse o mostrarse con `Get-Content` para capturarlos.

| Parte del Word | Captura y ubicación | Pie sugerido |
|:--|:--|:--|
| 3.12.1, ejecución backend | Consola al terminar `mvn clean verify`: total de pruebas, cero fallos, BUILD SUCCESS | Pruebas unitarias e integración del backend con MySQL aislado. |
| 3.12.2, ejecución frontend | Consola al terminar `npm run test:coverage`: TOTAL y resumen de cobertura | Pruebas Angular ejecutadas con Jasmine/Karma y Edge en modo headless. |
| 3.12.3, colección | Puede conservarse la captura de organización en Postman como referencia histórica. Actualizarla si enumera Izipay; añadir el resumen de Newman con solicitudes y aserciones sin fallos | Colección de contrato y humo HTTP ejecutada por Newman contra la API local. |
| 3.12.4, cobertura backend | Abrir `backend/target/site/jacoco/index.html` con doble clic; capturar cabecera y fila Total | JaCoCo: instrucciones, ramas y líneas del backend. El porcentaje de la primera columna corresponde a instrucciones. |
| 3.12.4, cobertura frontend | Abrir `frontend/coverage/frontend/index.html`; capturar cabecera con las cuatro métricas y tabla | Cobertura de archivos instrumentados por la suite Angular; líneas, sentencias, funciones y ramas. |

Texto para 3.12.4: «Se exige un mínimo de 80 % de cobertura de líneas en las
comprobaciones automáticas. Se reportan también ramas y, según la herramienta,
instrucciones, sentencias y funciones. La cobertura indica código ejecutado durante
las pruebas y se complementa con criterios de aceptación y regresiones funcionales».

En 3.12.5 referenciar la matriz de aceptación de este repositorio. No presentar la
colección como Playwright/Cypress ni como prueba E2E de interfaz: la rúbrica admite
la alternativa de colección Postman, ejecutada aquí mediante Newman.
