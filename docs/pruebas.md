# Pruebas y calidad

Punto **3.12** de la rúbrica.

## 1. Estrategia

| Nivel | Backend | Frontend |
|:--|:--|:--|
| Unitarias | JUnit 5 + Mockito (servicios y utilidades) | Jasmine + Karma (servicios, guards, interceptor, componentes) |
| Integración | `@SpringBootTest` + MockMvc + MySQL 8 (CI) | TestBed + `HttpClientTestingModule` |
| E2E / contrato | Colección Postman | — |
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
mvn verify               # tests + JaCoCo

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

### Resultado actual

- Backend: **32 pruebas**, 0 fallos (`mvn test` / `mvn verify`).
- Frontend: **33 pruebas**, 0 fallos (`npm run test:ci`).
- Cobertura JaCoCo: `backend/target/site/jacoco/index.html`.
- Cobertura Karma: `frontend/coverage/frontend/index.html`.
- Postman: `postman/MunaqFit.postman_collection.json`.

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

## 4. Postman

Colección: `postman/MunaqFit.postman_collection.json`.

Variables:
- `baseUrl` = `http://localhost:8080`
- `token`, `refreshToken`, `empleadoToken`

Carpetas:
1. Auth (login, refresh, validar-token)
2. Admin (usuarios paginado, inventario, ventas, kardex)
3. Empleado (menú, recetas, historial)
4. Seguridad (403 empleado en admin, refresh como access → 401)
5. Integraciones (health, SSE no testeable en Postman, Mercado Pago sandbox según la sección anterior)

## 5. CI

`.github/workflows/ci.yml` ejecuta en cada push/PR:
- Backend con MySQL 8 service: `mvn -B verify`.
- Frontend: `npm ci`, `npm run build`, `npm run test:ci`.
- Publica reportes de cobertura como artefactos.

## 6. Criterios de aceptación

Ver `docs/criterios-aceptacion.md` (mapa REQ → endpoint/UI/prueba).
