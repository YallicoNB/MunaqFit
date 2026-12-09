import { TestBed } from '@angular/core/testing';
import { NgForm } from '@angular/forms';
import { of, Subject, throwError } from 'rxjs';
import { HttpErrorResponse } from '@angular/common/http';
import { ProductoService } from '../../../service/producto.service';
import { AdminService } from '../../../service/admin.service';
import { Proveedor } from '../../../models/admin';
import { Producto } from '../../../models/producto';
import { InsumoEditor } from './insumo-editor';

describe('Edicion y alta de insumos', () => {
  let c: InsumoEditor;
  let productos: jasmine.SpyObj<ProductoService>;
  let admin: jasmine.SpyObj<AdminService>;
  const producto = { id: 4, nombre: 'Leche', categoria: { id: 2, nombre: 'Lacteos' }, unidadMedida: 'L',
    stockActual: 20, stockMinimo: 4, stockCritico: 2, costoUnitario: 3,
    proveedores: [{ id: 1, nombre: 'Proveedor', precioUnitario: 3, esPrincipal: true }] } as Producto;
  const form = () => ({ invalid: false, form: { markAllAsTouched: jasmine.createSpy() } }) as unknown as NgForm;
  let fixture: ReturnType<typeof TestBed.createComponent<InsumoEditor>>;
  beforeEach(() => {
    productos = jasmine.createSpyObj('ProductoService', ['listar', 'crear', 'actualizarDatos', 'eliminar']);
    admin = jasmine.createSpyObj('AdminService', ['listarProveedores']);
    productos.listar.and.returnValue(of([producto]));
    admin.listarProveedores.and.returnValue(of([
      { id: 1, nombre: 'Uno', estado: 'ACTIVO' }, { id: 2, nombre: 'Dos', estado: 'ACTIVO' },
      { id: 3, nombre: 'Inactivo', estado: 'INACTIVO' },
    ] as Proveedor[]));
    TestBed.configureTestingModule({ providers: [{ provide: ProductoService, useValue: productos }, { provide: AdminService, useValue: admin }] });
    fixture = TestBed.createComponent(InsumoEditor); c = fixture.componentInstance;
  });
  function editar(): void { fixture.componentRef.setInput('fila', { id: 4 }); c.ngOnInit(); }
  it('carga los datos editables y conserva las asignaciones del insumo', () => {
    editar(); expect(c.listo).toBeTrue(); expect(c.nombre).toBe('Leche'); expect(c.unidadMedida).toBe('L');
    expect(c.categorias.length).toBe(1); expect(c.asignaciones[0].proveedorId).toBe(1);
    expect(c.siguienteProveedor?.id).toBe(2); expect(c.opcionesProveedor(0).map(p => p.id)).toEqual([1, 2]);
    c.agregarProveedor(); expect(c.siguienteProveedor).toBeUndefined(); c.principal(1); c.quitarProveedor(1);
    expect(c.asignaciones[0].esPrincipal).toBeTrue();
  });
  it('no guarda si el insumo desaparece o falla la carga', () => {
    fixture.componentRef.setInput('fila', { id: 999 }); c.cargar(); expect(c.listo).toBeFalse(); expect(c.error).toBeTruthy();
    c.guardar(form()); expect(productos.crear).not.toHaveBeenCalled();
    productos.listar.and.returnValue(throwError(() => new HttpErrorResponse({ status: 503 })));
    c.cargar(); expect(c.cargando).toBeFalse(); expect(c.error).toBeTruthy();
  });
  it('valida campos obligatorios y limites de stock antes de enviar', () => {
    editar(); c.nombre=' '; c.guardar(form()); expect(productos.actualizarDatos).not.toHaveBeenCalled();
    c.nombre='Leche'; c.stockCritico=5; c.guardar(form()); expect(productos.actualizarDatos).not.toHaveBeenCalled();
    c.stockCritico=2; c.asignaciones[0].proveedorId=999; c.guardar(form()); expect(productos.actualizarDatos).not.toHaveBeenCalled();
  });
  it('edita sin enviar stock ni unidad y evita dos solicitudes simultaneas', () => {
    editar(); const pendiente=new Subject<Producto>(); productos.actualizarDatos.and.returnValue(pendiente);
    const emit=spyOn(c.guardado,'emit'); c.guardar(form()); c.guardar(form());
    expect(productos.actualizarDatos).toHaveBeenCalledTimes(1);
    const body=productos.actualizarDatos.calls.mostRecent().args[1];
    expect('stockActual' in body).toBeFalse(); expect('unidadMedida' in body).toBeFalse();
    pendiente.next(producto); expect(emit).toHaveBeenCalled();
  });
  it('crea un insumo con stock cero y permite reintentar tras un rechazo', () => {
    c.cargar(); c.nombre='Nuevo'; c.categoriaId=2; c.agregarProveedor();
    productos.crear.and.returnValue(throwError(() => new HttpErrorResponse({ status: 400, error: { message: 'Datos rechazados' } })));
    c.guardar(form()); expect(c.error).toBe('Datos rechazados'); expect(c.guardando).toBeFalse();
    const emit=spyOn(c.guardado,'emit'); productos.crear.and.returnValue(of(producto)); c.guardar(form());
    expect(productos.crear.calls.mostRecent().args[0].stockActual).toBe(0); expect(emit).toHaveBeenCalled();
  });
  it('respeta cancelar eliminacion y conserva el formulario si el servidor la rechaza', () => {
    editar(); const confirmacion=spyOn(window,'confirm').and.returnValue(false); c.eliminar(); expect(productos.eliminar).not.toHaveBeenCalled();
    confirmacion.and.returnValue(true); productos.eliminar.and.returnValue(throwError(() => new HttpErrorResponse({ status:409, error:{message:'Tiene recetas'} })));
    c.eliminar(); expect(c.guardando).toBeFalse(); expect(c.error).toBe('Tiene recetas');
    const emit=spyOn(c.guardado,'emit'); productos.eliminar.and.returnValue(of(undefined)); c.eliminar(); expect(emit).toHaveBeenCalled();
  });
});
