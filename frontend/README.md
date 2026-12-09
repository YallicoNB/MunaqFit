# Frontend

This project was generated using [Angular CLI](https://github.com/angular/angular-cli) version 20.3.2.

## Development server

To start a local development server, run:

```bash
ng serve
```

Once the server is running, open your browser and navigate to `http://localhost:4200/`. The application will automatically reload whenever you modify any of the source files.

## Code scaffolding

Angular CLI includes powerful code scaffolding tools. To generate a new component, run:

```bash
ng generate component component-name
```

For a complete list of available schematics (such as `components`, `directives`, or `pipes`), run:

```bash
ng generate --help
```

## Building

To build the project run:

```bash
ng build
```

This will compile your project and store the build artifacts in the `dist/` directory. By default, the production build optimizes your application for performance and speed.

## Running unit tests

To execute unit tests with the [Karma](https://karma-runner.github.io) test runner, use the following command:

```bash
ng test
```

## Running end-to-end tests

For end-to-end (e2e) testing, run:

```bash
ng e2e
```

Angular CLI does not come with an end-to-end testing framework by default. You can choose one that suits your needs.

## Additional Resources

For more information on using the Angular CLI, including detailed command references, visit the [Angular CLI Overview and Command Reference](https://angular.dev/tools/cli) page.

## Verificación de la etapa 4

La rama de interfaz se comprobó con la compilación de producción y la suite Angular. La referencia fue `ee926f1`, con los mismos presupuestos de `angular.json`.

- Paquete inicial sin comprimir, de 1.047,46 kB a 582,88 kB (−44 %).
- Transferencia inicial estimada por Angular, de 231,51 kB a 124,53 kB.
- CSS global, de 233,35 kB a 232,47 kB. El CSS de Inicio pasó de superar a cumplir el presupuesto de 6 kB.
- En el navegador, a 390 px, se revisaron el menú con teclado, el acceso al dashboard, los permisos del empleado, el formulario de insumos, la edición de usuarios, la tienda, el POS, el ticket y la caja. El IGV de prueba fue 10 % para comprobar que el POS lee la configuración.

Ejecuta `npm.cmd run build` y `npm.cmd run test:ci` desde `frontend`. En Windows, si Chrome no está instalado, configura `CHROME_BIN` con la ruta local de Edge. Los tests reproducen las respuestas de los contratos pendientes sin requerir credenciales, una base de datos o servicios de pago.

La apertura y el cierre de caja, el ticket, los términos versionados, la evaluación de pedidos grandes y el guardado de usuarios sin contraseña se probaron con respuestas simuladas. Su funcionamiento integrado depende de los endpoints del reparto. Las redes oficiales siguen pendientes de confirmación. Para editar un insumo, Angular vuelve a leer el stock justo antes del PUT existente. La protección atómica frente a un movimiento concurrente requiere un cambio en ese contrato.
