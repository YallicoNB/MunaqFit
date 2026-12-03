import { Router } from '@angular/router';
import { of, throwError } from 'rxjs';
import { Tienda } from './tienda';
import { TiendaService } from '../../service/tienda.service';

describe('Recuperación de pedidos web', () => {
  let c: Tienda;
  let service: jasmine.SpyObj<TiendaService>;
  beforeEach(() => {
    sessionStorage.clear();
    service = jasmine.createSpyObj('TiendaService', ['crear', 'catalogo', 'configuracion']);
    service.catalogo.and.returnValue(of([]));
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
});
