import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { API_URL } from '../core/api';
import { ProductoService } from './producto.service';

describe('Actualización de insumos', () => {
  it('edita datos sin enviar stock ni unidad ni reposición', () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const productos = TestBed.inject(ProductoService);
    const http = TestBed.inject(HttpTestingController);
    const url = `${API_URL}/productos/42`;
    productos.actualizarDatos(42, {
      nombre: 'Leche', categoriaId: 5, stockMinimo: 3, stockCritico: 1, costoUnitario: 12,
      proveedores: [{ proveedorId: 1, precioUnitario: 11, esPrincipal: true }],
    }).subscribe();
    const datosStock = {
      stockActual: 9.25, unidadMedida: 'L', ultimaReposicion: '2026-12-03T09:00:00', fechaCaducidad: '2026-12-15',
    };

    const actualizar = http.expectOne({ method: 'PUT', url });
    expect(actualizar.request.body.stockActual).toBeUndefined();
    expect(actualizar.request.body.unidadMedida).toBeUndefined();
    expect(actualizar.request.body.proveedores[0].proveedorId).toBe(1);
    actualizar.flush({ id: 42, ...datosStock });
    http.verify();
  });
});
