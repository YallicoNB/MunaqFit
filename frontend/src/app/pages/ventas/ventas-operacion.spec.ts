import { HttpErrorResponse } from '@angular/common/http';
import { fakeAsync, tick } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { Ventas } from './ventas';
import { VentaService } from '../../service/venta.service';
import { MercadoPagoService, SesionSandbox } from '../../service/mercadopago.service';
import { TiendaService } from '../../service/tienda.service';
import { Token } from '../../service/auth/token';
import { ToastService } from '../../shared/toast/toast.service';
import { Bebida } from '../../models/producto';
import { PagoRespuesta } from '../../models/venta';

describe('Operacion del punto de venta',()=>{
  let c:Ventas;let venta:jasmine.SpyObj<VentaService>;let mp:jasmine.SpyObj<MercadoPagoService>;
  let toast:jasmine.SpyObj<ToastService>;let tienda:jasmine.SpyObj<TiendaService>;
  const bebida:Bebida={id:1,nombre:'Atomic',descripcion:'QA',categoria:'Jugos',precio:16,imagenUrl:'',tiempoPreparacion:10,activo:true};
  const sesion:SesionSandbox={sesionId:3,ventaId:4,numeroPedido:'PED-QA',estadoVenta:'PENDIENTE',total:18.88,expiraEn:'2030-01-01T00:00:00',expirada:false,urlPago:'https://ejemplo.invalid/pagar/qa',publicKey:'ficticia',sandbox:true,items:[],intento:null};
  beforeEach(()=>{
    sessionStorage.clear();
    venta=jasmine.createSpyObj('VentaService',['menu','menuConStock','efectivo','buscarCliente']);
    mp=jasmine.createSpyObj('MercadoPagoService',['configuracion','crear','caja','renovar','cancelar']);
    toast=jasmine.createSpyObj('ToastService',['success','info','warning','error']);
    tienda=jasmine.createSpyObj('TiendaService',['configuracion','evaluar']);
    const token=jasmine.createSpyObj<Token>('Token',['getDni']);token.getDni.and.returnValue('87654321');
    venta.menuConStock.and.returnValue(of([{...bebida,cantidadDisponible:100}]));
    tienda.evaluar.and.returnValue(of({requiereCoordinacion:false,mensaje:null,contactoUrl:null,cantidadTotal:1}));
    mp.configuracion.and.returnValue(of({configurado:true,sandbox:true}));
    mp.crear.and.returnValue(of({...sesion}));mp.caja.and.returnValue(of({...sesion}));
    tienda.configuracion.and.returnValue(of({preparacionMinutos:15,igvTasa:.18,zonaHoraria:'America/Lima',sandbox:true}));
    c=new Ventas(venta,mp,token,toast,tienda);
    c.bebidas=[{...bebida,cantidadDisponible:100},{...bebida,id:2,precio:10,cantidadDisponible:100}];
    c.tasaIgv.set(.18);
  });
  afterEach(()=>{c.ngOnDestroy();sessionStorage.clear();});
  it('carga solo bebidas activas y combina categoria con busqueda',()=>{
    c.ngOnInit();expect(c.bebidas.length).toBe(1);expect(c.cargando).toBeFalse();expect(c.preparacionMinutos).toBe(15);
    c.bebidas.push({...bebida,id:3,cantidadDisponible:100,nombre:'Cafe QA',categoria:'Café'});
    expect(c.categorias).toEqual(['Café','Jugos']);c.busquedaBebida=' ATOMIC ';c.seleccionarCategoria('Jugos');
    expect(c.bebidasFiltradas.map(b=>b.id)).toEqual([1]);c.seleccionarCategoria('Café');expect(c.bebidasFiltradas).toEqual([]);
    c.busquedaBebida='';c.seleccionarCategoria(null);expect(c.bebidasFiltradas.length).toBe(2);
  });
  it('finaliza carga y comunica fallos de menu y configuracion',()=>{
    venta.menuConStock.and.returnValue(throwError(()=>new Error('sin red')));mp.configuracion.and.returnValue(throwError(()=>new Error('sin red')));
    tienda.configuracion.and.returnValue(throwError(()=>new Error('sin red')));c.ngOnInit();
    expect(c.cargando).toBeFalse();expect(c.errorCarga).toContain('No se pudo');expect(c.mercadoPagoConfigurado).toBeFalse();
    expect(c.preparacionMinutos).toBeNull();expect(c.metodosVisibles).toEqual(['EFECTIVO']);expect(toast.error).toHaveBeenCalled();
  });
  it('carrito calcula cantidades total y vuelto y elimina lineas a cero',()=>{
    c.agregar(bebida);c.agregar(bebida);c.agregar({...bebida,id:2,precio:10});c.aumentar(2);
    expect(c.cantidadTotal()).toBe(4);expect(c.subtotal()).toBe(52);expect(c.total()).toBeCloseTo(61.36);
    c.disminuir(2);c.quitarLinea(1);expect(c.cantidadTotal()).toBe(1);c.disminuir(2);expect(c.carrito()).toEqual([]);
    c.agregar(bebida);c.montoRecibido=20;expect(c.vueltoPrevisto()).toBeCloseTo(1.12);
    c.montoRecibido=1;expect(c.vueltoPrevisto()).toBe(0);c.elegirMetodo('YAPE');expect(c.vueltoPrevisto()).toBe(0);
    c.vaciar();expect(c.carrito()).toEqual([]);expect(toast.info).toHaveBeenCalled();c.vaciar();
  });
  it('recojo limpia la mesa y no abre cobro de un carrito vacio',()=>{
    c.abrirCobro();expect(c.cobroAbierto).toBeFalse();expect(toast.warning).toHaveBeenCalled();
    c.seleccionarMesa(2);expect(c.mesa).toBe(2);c.seleccionarMesa(2);expect(c.mesa).toBeNull();
    c.seleccionarMesa(3);c.cambiarTipoVenta('RECOJO');expect(c.mesa).toBeNull();
    c.agregar(bebida);c.abrirCobro();expect(c.montoRecibido).toBe(18.88);c.cerrarCobro();expect(c.cobroAbierto).toBeFalse();
    expect(c.rastrearLinea(0,{bebida,cantidad:1})).toBe(1);
  });
  it('efectivo exitoso conserva respuesta y limpia la solicitud recuperable',()=>{
    const pago={ventaId:4,montoTotal:18.88,vuelto:1.12,estadoVenta:'PAGADO'} as PagoRespuesta;
    venta.efectivo.and.returnValue(of(pago));c.agregar(bebida);c.montoRecibido=20;c.notas='  QA  ';c.confirmarPago();
    expect(c.estadoCobro).toBe('exito');expect(c.pagoCobrado).toEqual(pago);expect(c.carrito()).toEqual([]);
    expect(venta.efectivo.calls.mostRecent().args[0].notas).toBe('QA');expect(sessionStorage.getItem('mf-efectivo-87654321')).toBeNull();
    c.nuevoPedido();expect(c.estadoCobro).toBe('espera');expect(c.pagoCobrado).toBeNull();
  });
  it('no permite doble envio mientras el cobro sigue procesando',()=>{
    const pendiente=new Subject<PagoRespuesta>();venta.efectivo.and.returnValue(pendiente);
    c.agregar(bebida);c.confirmarPago();c.confirmarPago();c.cerrarCobro();c.abrirCobro();c.seleccionarMesa(3);c.cambiarTipoVenta('RECOJO');
    expect(venta.efectivo).toHaveBeenCalledTimes(1);expect(c.cobroAbierto).toBeTrue();expect(c.tipoVenta).toBe('RECOJO');expect(c.mesa).toBeNull();
    pendiente.complete();
  });
  it('un 400 permite corregir monto; un 409 conserva solicitud y avisa conflicto',()=>{
    c.agregar(bebida);c.montoRecibido=1;venta.efectivo.and.returnValue(throwError(()=>new HttpErrorResponse({status:400,error:{message:'Monto insuficiente'}})));
    c.confirmarPago();expect(c.mensajeError).toBe('Monto insuficiente');expect(sessionStorage.getItem('mf-efectivo-87654321')).toBeNull();
    venta.efectivo.and.returnValue(throwError(()=>new HttpErrorResponse({status:409,error:'Conflicto'})));c.montoRecibido=20;c.confirmarPago();
    expect(c.estadoCobro).toBe('error');expect(toast.warning).toHaveBeenCalled();expect(sessionStorage.getItem('mf-efectivo-87654321')).not.toBeNull();
  });
  it('mantiene UUID del cobro digital cuando se pierde la respuesta',()=>{
    mp.crear.and.returnValue(throwError(()=>new Error('sin conexion')));c.agregar(bebida);c.elegirMetodo('YAPE');c.confirmarPago();
    const solicitud=mp.crear.calls.mostRecent().args[0];c.nuevoPedido();c.crearEnlace();
    expect(mp.crear.calls.mostRecent().args[0]).toEqual(solicitud);expect(c.carrito().length).toBe(1);expect(c.mensajeError).toBe('sin conexion');
  });
  it('consulta hasta confirmacion y libera la solicitud al pagar',fakeAsync(()=>{
    c.agregar(bebida);c.crearEnlace();expect(c.estadoCobro).toBe('enlace');expect(c.carrito().length).toBe(0);
    c.nuevoPedido();expect(c.sesionPago).not.toBeNull();
    mp.caja.and.returnValue(of({...sesion,estadoVenta:'PAGADO'}));tick(4000);
    expect(c.sesionPago?.estadoVenta).toBe('PAGADO');expect(sessionStorage.getItem('mf-checkout-87654321')).toBeNull();
    expect(toast.success).toHaveBeenCalled();c.nuevoPedido();expect(c.sesionPago).toBeNull();tick(5000);expect(mp.caja).toHaveBeenCalledTimes(1);
  }));
  it('restaura una sesion de caja y comunica un fallo de recuperacion',()=>{
    sessionStorage.setItem('mf-checkout-87654321',JSON.stringify({sesionId:3,pedido:{solicitudId:'existente'}}));
    mp.caja.and.returnValue(throwError(()=>new Error('sin red')));c.ngOnInit();expect(c.mensajeEnlace).toContain('No se pudo recuperar');
  });
  it('renovacion y cancelacion usan la misma sesion y respetan confirmacion',()=>{
    c.sesionPago={...sesion};mp.renovar.and.returnValue(throwError(()=>new HttpErrorResponse({status:409,error:{message:'No renovable'}})));
    c.renovarEnlace();expect(c.mensajeEnlace).toBe('No renovable');
    const confirmar=spyOn(window,'confirm').and.returnValue(false);c.cancelarEnlace();expect(mp.cancelar).not.toHaveBeenCalled();
    confirmar.and.returnValue(true);mp.cancelar.and.returnValue(of({...sesion,estadoVenta:'CANCELADO'}));c.cancelarEnlace();
    expect(c.sesionPago?.estadoVenta).toBe('CANCELADO');expect(mp.cancelar).toHaveBeenCalledWith(3);
  });
  it('fidelidad valida entrada y diferencia cliente existente de nuevo',()=>{
    c.dniCliente='1';c.buscarCliente();expect(venta.buscarCliente).not.toHaveBeenCalled();
    venta.buscarCliente.and.returnValue(of({id:1,nombre:'QA',telefono:'999888777',email:null,visitas:9,umbralPremio:10,ultimaVisita:null,fechaRegistro:'2026-12-08T09:00:00'}));c.dniCliente='55550001';c.buscarCliente();
    expect(c.buscandoCliente).toBeFalse();expect(c.clienteInfo?.visitas).toBe(9);
    venta.buscarCliente.and.returnValue(throwError(()=>new Error('no encontrado')));c.buscarCliente();expect(c.clienteInfo).toBeNull();expect(c.mensajeCliente).toContain('No se pudo');
    c.limpiarCliente();expect(c.dniCliente).toBe('');expect(c.clienteInfo).toBeNull();
  });
});
