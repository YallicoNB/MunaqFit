import { HttpErrorResponse } from '@angular/common/http';
import { of, throwError } from 'rxjs';
import { Ventas } from './ventas';
import { VentaService } from '../../service/venta.service';
import { MercadoPagoService } from '../../service/mercadopago.service';
import { Token } from '../../service/auth/token';
import { ToastService } from '../../shared/toast/toast.service';
import { Bebida } from '../../models/producto';
import { TiendaService } from '../../service/tienda.service';

describe('Recuperación de caja',()=>{
  let ventas:jasmine.SpyObj<VentaService>;
  let mp:jasmine.SpyObj<MercadoPagoService>;
  let token:jasmine.SpyObj<Token>;
  let toast:jasmine.SpyObj<ToastService>;
  let c:Ventas;
  let tienda:jasmine.SpyObj<TiendaService>;
  const bebida:Bebida={id:1,nombre:'Prueba',descripcion:'',precio:16,categoria:'',imagenUrl:'',tiempoPreparacion:10,activo:true};
  beforeEach(()=>{
    sessionStorage.clear();
    ventas=jasmine.createSpyObj('VentaService',['efectivo','menuConStock']);
    mp=jasmine.createSpyObj('MercadoPagoService',['configuracion']);
    token=jasmine.createSpyObj('Token',['getDni']); token.getDni.and.returnValue('87654321');
    toast=jasmine.createSpyObj('ToastService',['info','warning','error']);
    ventas.menuConStock.and.returnValue(of([{ ...bebida, cantidadDisponible: 2 }]));
    tienda=jasmine.createSpyObj('TiendaService',['configuracion', 'evaluar']);
    tienda.evaluar.and.returnValue(of(null));
    tienda.configuracion.and.returnValue(of({preparacionMinutos:10,igvTasa:0.18,zonaHoraria:'America/Lima',sandbox:true}));
    mp.configuracion.and.returnValue(of({configurado:false,sandbox:true,publicKey:''}));
    ventas.efectivo.and.returnValue(throwError(()=>new HttpErrorResponse({status:0})));
    c = new Ventas(ventas, mp, token, toast, tienda);
    c.ngOnInit();
    c.agregar(bebida);
    c.montoRecibido = 20;
  });
  afterEach(()=>{c.ngOnDestroy();sessionStorage.clear();});
  it('recupera el mismo cobro después de perder conexión y recargar',()=>{
    c.confirmarPago();const solicitud=ventas.efectivo.calls.mostRecent().args;
    const recargada=new Ventas(ventas,mp,token,toast,tienda);recargada.ngOnInit();
    expect(JSON.stringify(ventas.efectivo.calls.mostRecent().args)).toBe(JSON.stringify(solicitud));
    recargada.ngOnDestroy();
  });
  it('conserva carrito, método y solicitud mientras el resultado sea incierto',()=>{
    c.confirmarPago();c.aumentar(1);c.disminuir(1);c.quitarLinea(1);c.vaciar();c.elegirMetodo('YAPE');c.nuevoPedido();
    expect(c.cantidadTotal()).toBe(1);expect(c.tipoPago).toBe('EFECTIVO');
    c.confirmarPago();
    expect(ventas.efectivo.calls.argsFor(0)[0].solicitudId).toBe(ventas.efectivo.calls.argsFor(1)[0].solicitudId);
  });
  it('usa la tasa del servidor y no supera la disponibilidad', () => {
    tienda.configuracion.and.returnValue(of({
      preparacionMinutos: 10, igvTasa: 0.1, zonaHoraria: 'America/Lima', sandbox: true,
    }));
    c.cargarConfiguracion();
    c.aumentar(1);
    c.aumentar(1);
    expect(c.cantidadTotal()).toBe(2);
    expect(c.igv()).toBe(3.2);
    expect(c.tipoVenta).toBe('RECOJO');
    c.agregar({ ...bebida, id: 99 });
    expect(c.cantidadTotal()).toBe(2);
  });

  it('muestra la coordinación antes de abrir un cobro nuevo', () => {
    tienda.evaluar.and.returnValue(of({
      requiereCoordinacion: true, mensaje: 'Coordina el pedido', contactoUrl: 'https://example.com/contacto', cantidadTotal: 1,
    }));
    c.abrirCobro();
    expect(c.cobroAbierto).toBeFalse();
    expect(c.contactoCoordinacion).toBe('https://example.com/contacto');
    expect(ventas.efectivo).not.toHaveBeenCalled();
  });
});
