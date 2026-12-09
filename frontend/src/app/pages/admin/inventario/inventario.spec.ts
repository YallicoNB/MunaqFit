import { HttpErrorResponse } from '@angular/common/http';
import { FormBuilder } from '@angular/forms';
import { of, Subject, throwError } from 'rxjs';
import { Inventario } from './inventario';
import { AdminService } from '../../../service/admin.service';
import { ProductoInventario, PageResponse } from '../../../models/admin';

describe('Inventario: reposicion y consulta', () => {
  let api: jasmine.SpyObj<AdminService>;
  let pantalla: Inventario;
  const producto: ProductoInventario = { id: 4, nombre: 'Naranja', stockActual: 2,
    stockMinimo: 3, stockCritico: 1, unidadMedida: 'KG', costoUnitario: 3, fechaCaducidad: null };
  const pagina: PageResponse<ProductoInventario> = { contenido: [producto], pagina: 0,
    tamano: 20, totalElementos: 21, totalPaginas: 2 };
  beforeEach(() => {
    api = jasmine.createSpyObj('AdminService', ['inventario', 'stockCritico', 'stockBajo', 'reabastecer']);
    api.inventario.and.returnValue(of(pagina)); api.stockCritico.and.returnValue(of([producto]));
    api.stockBajo.and.returnValue(of([producto])); pantalla = new Inventario(new FormBuilder(), api);
  });
  it('carga pagina, alertas y nombres de productos críticos', () => {
    expect(pantalla.productos).toEqual([]); expect(pantalla.totalPaginas).toBe(0);
    pantalla.ngOnInit(); expect(pantalla.productosFiltrados).toEqual([producto]);
    expect(pantalla.totalPaginas).toBe(2); expect(pantalla.bajos).toEqual([producto]);
    expect(pantalla.nombresCriticos).toBe('Naranja'); expect(pantalla.cargando).toBeFalse();
  });
  it('reinicia la pagina al buscar y evita indices fuera de rango', () => {
    pantalla.ngOnInit(); pantalla.irPagina(1); expect(pantalla.paginaActual).toBe(1);
    api.inventario.calls.reset(); pantalla.irPagina(-1); pantalla.irPagina(2);
    expect(api.inventario).not.toHaveBeenCalled();
    pantalla.busqueda = 'naranja'; pantalla.buscar();
    expect(api.inventario).toHaveBeenCalledOnceWith(0, 20, 'naranja');
  });
  it('informa el fallo de consulta y finaliza el indicador de carga', () => {
    api.inventario.and.returnValue(throwError(() => new Error('sin red')));
    pantalla.cargar(); expect(pantalla.error).toContain('No se pudo cargar'); expect(pantalla.cargando).toBeFalse();
  });
  it('clasifica los limites de stock y respeta las alertas del servidor', () => {
    expect(pantalla.nivel({ ...producto, stockActual: 1 })).toBe('critico');
    expect(pantalla.nivel(producto)).toBe('bajo');
    expect(pantalla.nivel({ ...producto, stockActual: 4 })).toBe('normal');
    expect(pantalla.nivel({ ...producto, stockActual: 10, estadoStock: 'CRITICO' })).toBe('critico');
    expect(pantalla.nivel({ ...producto, stockActual: 10, estadoStock: 'BAJO' })).toBe('bajo');
    expect(pantalla.abreviarUnidad('UNIDAD')).toBe('U'); expect(pantalla.abreviarUnidad('KG')).toBe('KG');
  });
  it('abre el producto seleccionado y no envia cantidades invalidas', () => {
    pantalla.abrirFormulario(producto); expect(pantalla.productoSeleccionado).toBe(producto);
    expect(pantalla.mostrarFormulario).toBeTrue(); pantalla.reabastecer();
    expect(api.reabastecer).not.toHaveBeenCalled(); expect(pantalla.formReabastecer.touched).toBeTrue();
    pantalla.formReabastecer.setValue({ cantidad: -2, motivo: 'QA' }); pantalla.reabastecer();
    expect(api.reabastecer).not.toHaveBeenCalled();
  });
  it('envia cantidad y motivo, cierra el formulario y vuelve a consultar al confirmar', () => {
    const respuesta = new Subject<string>(); api.reabastecer.and.returnValue(respuesta);
    pantalla.abrirFormulario(producto); pantalla.formReabastecer.setValue({ cantidad: 2.5, motivo: 'Compra QA' });
    pantalla.reabastecer(); expect(pantalla.guardando).toBeTrue();
    expect(api.reabastecer).toHaveBeenCalledOnceWith({ productoId: 4, cantidad: 2.5, motivo: 'Compra QA' });
    respuesta.next('Reposicion registrada'); expect(pantalla.mensaje).toBe('Reposicion registrada');
    expect(pantalla.mostrarFormulario).toBeFalse(); expect(pantalla.guardando).toBeFalse();
    expect(api.inventario).toHaveBeenCalled();
  });
  it('conserva el formulario ante un error y muestra su causa', () => {
    pantalla.abrirFormulario(producto); pantalla.formReabastecer.setValue({ cantidad: 1, motivo: 'Compra QA' });
    for (const [error, mensaje] of [[new HttpErrorResponse({status:409,error:{message:'Conflicto de stock'}}), 'Conflicto de stock'],
      [new HttpErrorResponse({status:400,error:'Solicitud rechazada'}), 'Solicitud rechazada'], [{}, 'No se pudo reabastecer el insumo.']] as const) {
      api.reabastecer.and.returnValue(throwError(() => error)); pantalla.reabastecer();
      expect(pantalla.errorReposicion).toBe(mensaje); expect(pantalla.guardando).toBeFalse();
      expect(pantalla.mostrarFormulario).toBeTrue();
    }
  });
  it('usa una confirmacion predeterminada si el servidor no devuelve texto', () => {
    api.reabastecer.and.returnValue(of('')); pantalla.abrirFormulario(producto);
    pantalla.formReabastecer.setValue({ cantidad: 1, motivo: 'Compra QA' }); pantalla.reabastecer();
    expect(pantalla.mensaje).toBe('Stock actualizado');
  });
});
