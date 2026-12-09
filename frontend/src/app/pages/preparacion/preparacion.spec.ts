import { fakeAsync, tick } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { Preparacion } from './preparacion';
import { PedidoPreparacion, PreparacionService } from '../../service/preparacion.service';
import { TiendaService } from '../../service/tienda.service';
import { Token } from '../../service/auth/token';

describe('Preparacion: cola y transiciones', () => {
  let servicio: jasmine.SpyObj<PreparacionService>;
  let componente: Preparacion;
  const pedido = (estado: PedidoPreparacion['estadoPreparacion'] = 'POR_PREPARAR'): PedidoPreparacion => ({
    ventaId: 7, numeroPedido: 'PED-QA', tipoVenta: 'RECOJO', mesa: null,
    estadoPreparacion: estado, preparacionMinutos: 15, listoEstimadoEn: null,
    contactoNombre: 'Cliente QA', notas: null, items: [{ nombre: 'Atomic', cantidad: 1, subtotal: 16 }],
  });
  beforeEach(() => {
    servicio = jasmine.createSpyObj('PreparacionService', ['cola', 'avanzar', 'tiempo']);
    servicio.cola.and.returnValue(of([pedido()]));
    const tienda = jasmine.createSpyObj<TiendaService>('TiendaService', ['configuracion']);
    tienda.configuracion.and.returnValue(of({ preparacionMinutos: 15 } as any));
    componente = new Preparacion(servicio, {} as Token, tienda);
  });
  afterEach(() => componente.ngOnDestroy());

  it('consulta inmediatamente, actualiza cada cinco segundos y detiene la consulta al salir', fakeAsync(() => {
    componente.ngOnInit(); tick(0);
    expect(componente.minutos).toBe(15);
    expect(componente.pedidos[0].ventaId).toBe(7);
    expect(componente.cargando).toBeFalse();
    tick(5000); expect(servicio.cola).toHaveBeenCalledTimes(2);
    componente.ngOnDestroy(); tick(5000);
    expect(servicio.cola).toHaveBeenCalledTimes(2);
  }));
  it('se recupera de un fallo de red en la siguiente consulta', fakeAsync(() => {
    servicio.cola.and.returnValues(throwError(() => new Error('sin red')), of([pedido()]));
    componente.ngOnInit(); tick(0);
    expect(componente.error).toContain('volverá a intentar');
    expect(componente.cargando).toBeFalse();
    tick(5000); expect(componente.error).toBe(''); expect(componente.pedidos.length).toBe(1);
    componente.ngOnDestroy();
  }));
  it('no inicia otra consulta mientras la anterior está pendiente', fakeAsync(() => {
    const respuesta = new Subject<PedidoPreparacion[]>(); servicio.cola.and.returnValue(respuesta);
    componente.ngOnInit(); tick(10000);
    expect(servicio.cola).toHaveBeenCalledTimes(1);
    respuesta.next([]); respuesta.complete(); tick(5000);
    expect(servicio.cola).toHaveBeenCalledTimes(2); componente.ngOnDestroy();
  }));
  it('ofrece únicamente la transición siguiente de cada estado', () => {
    expect(componente.siguiente(pedido())).toBe('EN_PREPARACION');
    expect(componente.siguiente(pedido('EN_PREPARACION'))).toBe('LISTO');
    expect(componente.siguiente(pedido('LISTO'))).toBe('ENTREGADO');
    expect(componente.siguiente(pedido('ENTREGADO'))).toBeNull();
    componente.avanzar(pedido('ENTREGADO')); expect(servicio.avanzar).not.toHaveBeenCalled();
  });
  it('evita doble avance y sustituye el pedido con la respuesta del servidor', () => {
    const respuesta = new Subject<PedidoPreparacion>(); servicio.avanzar.and.returnValue(respuesta);
    componente.pedidos = [pedido()]; componente.avanzar(pedido()); componente.avanzar(pedido());
    expect(servicio.avanzar).toHaveBeenCalledOnceWith(pedido(), 'EN_PREPARACION');
    respuesta.next(pedido('EN_PREPARACION'));
    expect(componente.pedidos[0].estadoPreparacion).toBe('EN_PREPARACION');
    expect(componente.ocupados.size).toBe(0);
  });
  it('retira de la cola un pedido entregado', () => {
    servicio.avanzar.and.returnValue(of(pedido('ENTREGADO')));
    componente.pedidos = [pedido('LISTO')]; componente.avanzar(pedido('LISTO'));
    expect(componente.pedidos).toEqual([]);
  });
  it('permite reintentar después de un conflicto y muestra el mensaje recibido', () => {
    servicio.avanzar.and.returnValue(throwError(() => ({ error: { message: 'Estado cambiado por otro empleado' } })));
    componente.avanzar(pedido()); expect(componente.error).toContain('otro empleado');
    expect(componente.ocupados.size).toBe(0);
    servicio.avanzar.and.returnValue(throwError(() => ({})));
    componente.avanzar(pedido()); expect(componente.error).toBe('No se pudo actualizar el pedido.');
  });
  it('guarda el tiempo una sola vez mientras espera y libera el formulario al terminar', () => {
    const respuesta = new Subject<unknown>(); servicio.tiempo.and.returnValue(respuesta);
    componente.minutos = 20; componente.guardarTiempo(); componente.guardarTiempo();
    expect(servicio.tiempo).toHaveBeenCalledOnceWith(20);
    respuesta.next({}); expect(componente.guardando).toBeFalse(); expect(componente.error).toBe('');
  });
  it('muestra los errores de configuración y permite un nuevo intento', () => {
    servicio.tiempo.and.returnValue(throwError(() => ({ error: { message: 'Tiempo fuera de rango' } })));
    componente.guardarTiempo(); expect(componente.error).toBe('Tiempo fuera de rango');
    expect(componente.guardando).toBeFalse();
    servicio.tiempo.and.returnValue(throwError(() => ({})));
    componente.guardarTiempo(); expect(componente.error).toBe('No se pudo guardar.');
  });
});
