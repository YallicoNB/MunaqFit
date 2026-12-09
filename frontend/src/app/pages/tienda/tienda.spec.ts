import { Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { Tienda } from './tienda';
import { TiendaService } from '../../service/tienda.service';

describe('Recuperación de pedidos web', () => {
  let c: Tienda;
  let service: jasmine.SpyObj<TiendaService>;
  beforeEach(() => {
    sessionStorage.clear();
    service = jasmine.createSpyObj('TiendaService', ['crear', 'catalogo', 'configuracion', 'terminos', 'evaluar']);
    service.catalogo.and.returnValue(of([]));
    service.terminos.and.returnValue(of(null));
    service.evaluar.and.returnValue(of(null));
    service.configuracion.and.returnValue(of({ preparacionMinutos:10, igvTasa:0.18, zonaHoraria:'America/Lima', sandbox:true }));
    c = new Tienda(service, jasmine.createSpyObj<Router>('Router', ['navigate']));
    c.bebidas = [{id:1,nombre:'Prueba',descripcion:'',precio:10,imagenUrl:'',categoria:'',disponible:true,cantidadDisponible:5}];
    c.cantidades={1:1}; c.nombre='Cliente prueba'; c.celular='999888777';
  });
  afterEach(() => sessionStorage.clear());
  it('conserva la solicitud tras una respuesta perdida y al recargar', () => {
    service.crear.and.returnValue(throwError(() => ({status:0})));
    c.confirmar();
    const original = service.crear.calls.mostRecent().args[0];
    expect(original.email).toBeUndefined();
    expect(c.revisionPermitida).toBeFalse();
    c.revisar();
    expect(c.pendiente?.solicitudId).toBe(original.solicitudId);
    const recargada = new Tienda(service, jasmine.createSpyObj<Router>('Router', ['navigate']));
    recargada.ngOnInit(); recargada.confirmar();
    expect(JSON.stringify(service.crear.calls.mostRecent().args[0])).toBe(JSON.stringify(original));
  });
  it('permite corregir un pedido rechazado por validación', () => {
    service.crear.and.returnValue(throwError(() => ({status:400})));
    c.confirmar(); expect(c.revisionPermitida).toBeTrue();
    c.revisar(); expect(c.pendiente).toBeNull();
    expect(sessionStorage.getItem('mf-pedido-web-pendiente')).toBeNull();
  });
  it('un conflicto no permite crear otro pedido automáticamente', () => {
    service.crear.and.returnValue(throwError(() => ({status:409})));
    c.confirmar(); expect(c.revisionPermitida).toBeFalse();
  });
  it('exige aceptación cuando el servidor publica términos y envía su versión', () => {
    c.terminos = { version: 'mock-v1', contenido: 'Recojo de prueba', vigenteDesde: '2026-12-03T09:00:00' };
    service.crear.and.returnValue(throwError(() => ({ status: 0 })));
    c.confirmar();
    expect(service.crear).not.toHaveBeenCalled();
    c.aceptaTerminos = true;
    c.confirmar();
    const pedido = service.crear.calls.mostRecent().args[0];
    expect(pedido.terminosVersion).toBe('mock-v1');
    expect(pedido.aceptaTerminos).toBeTrue();
  });

  it('muestra el aviso de pedido grande sin iniciar un cobro ni guardar una solicitud', () => {
    service.evaluar.and.returnValue(of({
      requiereCoordinacion: true, mensaje: 'Coordina el pedido', contactoUrl: 'https://example.com/contacto', cantidadTotal: 1,
    }));
    c.confirmar();
    expect(service.crear).not.toHaveBeenCalled();
    expect(c.pendiente).toBeNull();
    expect(c.coordinacion?.mensaje).toBe('Coordina el pedido');
  });
});
