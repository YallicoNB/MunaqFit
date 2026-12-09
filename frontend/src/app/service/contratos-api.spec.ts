import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { API_URL } from '../core/api';
import { AdminService } from './admin.service';
import { VentaService } from './venta.service';
import { ProductoService } from './producto.service';
import { ReporteService } from './reporte.service';
import { PreparacionService, PedidoPreparacion } from './preparacion.service';
import { MercadoPagoService, PedidoSandbox, PagoSandbox } from './mercadopago.service';
import { AuthService } from './auth/auth.service';
import { Token } from './auth/token';
import { Observable } from 'rxjs';

describe('Contratos HTTP de operacion y administracion', () => {
  let http: HttpTestingController;
  beforeEach(() => TestBed.configureTestingModule({providers:[provideHttpClient(),provideHttpClientTesting()]}));
  beforeEach(() => http=TestBed.inject(HttpTestingController));
  afterEach(() => {http.verify();localStorage.clear();});
  function comprobar<T>(operacion:Observable<T>, ruta:string, metodo:string, cuerpo?:unknown):void {
    let recibido:unknown;
    operacion.subscribe(r=>recibido=r);
    const req=http.expectOne(`${API_URL}${ruta}`);
    expect(req.request.method).toBe(metodo);
    if(cuerpo!==undefined)expect(req.request.body).toEqual(cuerpo);
    const respuesta = req.request.responseType === 'text' ? 'confirmado' : {resultado:'confirmado'};
    req.flush(respuesta);
    expect(recibido).toEqual(respuesta);
  }
  it('envia filtros de inventario sin perder paginacion ni categoria',()=>{
    TestBed.inject(AdminService).inventario(2,10,'Limón & menta',4,true).subscribe();
    const req=http.expectOne(r=>r.url===`${API_URL}/admin/inventario`);
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('pagina')).toBe('2');expect(req.request.params.get('tamano')).toBe('10');
    expect(req.request.params.get('busqueda')).toBe('Limón & menta');expect(req.request.params.get('categoriaId')).toBe('4');
    expect(req.request.params.get('soloBajo')).toBe('true');req.flush({contenido:[]});
  });
  it('omite filtros opcionales y usa pagina cero por defecto',()=>{
    const s=TestBed.inject(AdminService);s.inventario().subscribe();
    let req=http.expectOne(r=>r.url.endsWith('/admin/inventario'));
    expect(req.request.params.keys().sort()).toEqual(['pagina','tamano']);req.flush({contenido:[]});
    s.listarVentas().subscribe();req=http.expectOne(r=>r.url.endsWith('/admin/ventas'));
    expect(req.request.params.get('pagina')).toBe('0');expect(req.request.params.get('tamano')).toBe('20');req.flush({contenido:[]});
  });
  it('conserva filtros de usuarios y de ventas',()=>{
    const s=TestBed.inject(AdminService);s.listarUsuarios(1,5,'QA','INACTIVO').subscribe();
    let req=http.expectOne(r=>r.url.endsWith('/admin/usuarios'));
    expect(req.request.params.get('busqueda')).toBe('QA');expect(req.request.params.get('estado')).toBe('INACTIVO');req.flush({contenido:[]});
    s.listarVentas({pagina:2,tamano:4,fecha:'2026-12-08',empleadoId:7,estado:'PAGADO'}).subscribe();
    req=http.expectOne(r=>r.url.endsWith('/admin/ventas'));expect(req.request.params.get('empleadoId')).toBe('7');
    expect(req.request.params.get('fecha')).toBe('2026-12-08');expect(req.request.params.get('estado')).toBe('PAGADO');req.flush({contenido:[]});
  });
  it('distingue reabastecer, cambiar rol y cambiar estado',()=>{
    const s=TestBed.inject(AdminService);const reposicion={productoId:4,cantidad:2,motivo:'Compra QA'};
    comprobar(s.reabastecer(reposicion),'/admin/inventario/reabastecer','POST',reposicion);
    comprobar(s.cambiarRol(8,'EMPLEADO'),'/admin/usuarios/8/rol','PUT',{rol:'EMPLEADO'});
    s.cambiarEstadoVenta(3,'CANCELADO').subscribe();const req=http.expectOne(r=>r.url.endsWith('/admin/ventas/3/estado'));
    expect(req.request.method).toBe('PUT');expect(req.request.body).toBeNull();expect(req.request.params.get('nuevoEstado')).toBe('CANCELADO');req.flush({});
  });
  it('crea e inactiva personal y administra proveedores',()=>{
    const s=TestBed.inject(AdminService),u={dni:'55550001',nombreCompleto:'QA',email:'qa@example.com',password:'Prueba12345'};
    comprobar(s.crearUsuario(u),'/admin/usuarios','POST',u);comprobar(s.eliminarUsuario(8),'/admin/usuarios/8','DELETE');
    comprobar(s.listarProveedores(),'/admin/proveedores','GET');
    comprobar(s.crearProveedor({nombre:'QA'}),'/admin/proveedores','POST',{nombre:'QA'});
    comprobar(s.actualizarProveedor(4,{nombre:'QA editado'}),'/admin/proveedores/4','PUT',{nombre:'QA editado'});
    comprobar(s.eliminarProveedor(4),'/admin/proveedores/4','DELETE');
    comprobar(s.stockCritico(),'/admin/inventario/critico','GET');comprobar(s.stockBajo(),'/admin/inventario/bajo','GET');
  });
  it('propaga rechazo de API sin emitir un exito',()=>{
    let exito=false,status=0;TestBed.inject(AdminService).crearProveedor({nombre:'QA'}).subscribe({next:()=>exito=true,error:e=>status=e.status});
    http.expectOne(`${API_URL}/admin/proveedores`).flush({message:'Conflicto'},{status:409,statusText:'Conflict'});
    expect(status).toBe(409);expect(exito).toBeFalse();
  });
  it('consulta insumos y receta de bebida por rutas distintas',()=>{
    const s=TestBed.inject(ProductoService);
    comprobar(s.listar(),'/productos','GET');comprobar(s.obtener(3),'/productos/3','GET');
    comprobar(s.porCategoria(2),'/productos/categoria/2','GET');comprobar(s.recetaDe(5),'/empleado/menu/receta/5','GET');
    s.buscar('Limón').subscribe();const req=http.expectOne(r=>r.url.endsWith('/productos/buscar'));
    expect(req.request.params.get('nombre')).toBe('Limón');req.flush([]);
  });
  it('envia el mismo UUID de efectivo y los importes sin crear una segunda solicitud',()=>{
    const s=TestBed.inject(VentaService),pedido:PedidoSandbox={solicitudId:'uuid-qa',tipoVenta:'RECOJO',detalles:[{bebidaId:1,cantidad:1}]};
    comprobar(s.efectivo(pedido,20),'/empleado/ventas/efectivo','POST',{pedido,montoRecibido:20});
    comprobar(s.calcularVuelto(18.88,20),'/empleado/ventas/vuelto','POST',{total:18.88,recibido:20});
    comprobar(s.registrarPago({ventaId:3,montoPagado:20,tipoPago:'EFECTIVO'}),'/empleado/ventas/pago','POST',{ventaId:3,montoPagado:20,tipoPago:'EFECTIVO'});
    comprobar(s.historial(),'/empleado/ordenes/historial','GET');comprobar(s.detalleOrden(3),'/empleado/ordenes/3/detalle','GET');
    comprobar(s.menu(),'/empleado/menu/bebidas','GET');
  });
  it('mantiene rutas del programa de fidelidad existente',()=>{
    const s=TestBed.inject(VentaService);
    comprobar(s.registrarCliente({nombre:'Cliente QA'}),'/empleado/fidelidad/registrar','POST',{nombre:'Cliente QA'});
    comprobar(s.registrarVisita(4),'/empleado/fidelidad/4/visita','POST',{});
  });
  it('envia estado anterior al avanzar preparacion y separa configuracion administrativa',()=>{
    const s=TestBed.inject(PreparacionService);const p={ventaId:3,estadoPreparacion:'POR_PREPARAR'} as PedidoPreparacion;
    comprobar(s.cola(),'/empleado/preparacion','GET');
    comprobar(s.avanzar(p,'EN_PREPARACION'),'/empleado/preparacion/3','PUT',{estado:'EN_PREPARACION',estadoAnterior:'POR_PREPARAR'});
    comprobar(s.tiempo(15),'/admin/configuracion/preparacion','PUT',{minutos:15});
  });
  it('conserva el token publico y el intento al consultar o pagar',()=>{
    const s=TestBed.inject(MercadoPagoService),pago:PagoSandbox={intentoId:'intento-qa',metodo:'YAPE',token:'ficticio',email:'test_payer@example.com',celular:'111111111'};
    comprobar(s.consultar('enlace-qa'),'/public/pagos/enlace-qa','GET');
    comprobar(s.sincronizar('enlace-qa'),'/public/pagos/enlace-qa/sincronizar','POST',{});
    comprobar(s.pagar('enlace-qa',pago),'/public/pagos/enlace-qa/pagar','POST',pago);
  });
  it('gestiona la sesion de caja sin usar rutas publicas',()=>{
    const s=TestBed.inject(MercadoPagoService),pedido:PedidoSandbox={solicitudId:'uuid-qa',tipoVenta:'LOCAL',mesa:1,detalles:[{bebidaId:2,cantidad:1}]};
    comprobar(s.configuracion(),'/mercadopago/configuracion','GET');comprobar(s.crear(pedido),'/mercadopago/sesiones','POST',pedido);
    comprobar(s.caja(4),'/mercadopago/sesiones/4','GET');comprobar(s.renovar(4),'/mercadopago/sesiones/4/renovar','POST',{});
    comprobar(s.cancelar(4),'/mercadopago/sesiones/4/cancelar','POST',{});
  });
  it('limpia la sesion si el servidor rechaza su validacion',()=>{
    const token=TestBed.inject(Token);spyOn(token,'cerrarSesion');let valida=true;
    TestBed.inject(AuthService).comprobarSesion().subscribe(v=>valida=v);
    http.expectOne(`${API_URL}/auth/validar-token`).flush({}, {status:401,statusText:'Unauthorized'});
    expect(valida).toBeFalse();expect(token.cerrarSesion).toHaveBeenCalled();
  });
  it('propaga validacion positiva y envia refresh y recuperacion con sus contratos',()=>{
    const s=TestBed.inject(AuthService);let valida=false;s.comprobarSesion().subscribe(v=>valida=v);
    http.expectOne(`${API_URL}/auth/validar-token`).flush({valido:true});expect(valida).toBeTrue();
    comprobar(s.recuperarPassword('qa@example.com'),'/auth/forgot-password','POST',{email:'qa@example.com'});
    comprobar(s.resetearPassword('recuperacion-qa','NuevaClave123'),'/auth/reset-password','POST',{token:'recuperacion-qa',newPassword:'NuevaClave123'});
    comprobar(s.refrescarToken('refresh-qa'),'/auth/refresh','POST',{refreshToken:'refresh-qa'});
    const t=TestBed.inject(Token);spyOn(t,'getRefreshToken').and.returnValue('refresh-qa');spyOn(t,'getToken').and.returnValue('access-qa');
    s.cerrarSesion().subscribe();const req=http.expectOne(`${API_URL}/auth/logout`);
    expect(req.request.body).toEqual({refreshToken:'refresh-qa'});expect(req.request.headers.get('Authorization')).toBe('Bearer access-qa');req.flush({});
  });
  it('consulta reportes con el rango completo y filtros del kardex',()=>{
    const s=TestBed.inject(ReporteService);comprobar(s.metricas(),'/admin/dashboard/metricas','GET');comprobar(s.valorizacion(),'/admin/reportes/valorizacion','GET');
    const consultas:Observable<unknown>[]=[s.ventas('2026-12-01T00:00:00','2026-12-08T00:00:00'),s.ranking('2026-12-01T00:00:00','2026-12-08T00:00:00')];
    for(const op of consultas){
      op.subscribe();const req=http.expectOne(r=>r.url.endsWith('/ventas')||r.url.endsWith('/ranking'));
      expect(req.request.params.get('inicio')).toBe('2026-12-01T00:00:00');expect(req.request.params.get('fin')).toBe('2026-12-08T00:00:00');req.flush([]);
    }
    s.obtenerKardex({fechaDesde:'2026-12-01T00:00:00',fechaHasta:'2026-12-08T00:00:00',productoId:2,tipo:'INGRESO',usuarioId:4,pagina:1,tamano:5}).subscribe();
    const req=http.expectOne(r=>r.url.endsWith('/kardex'));expect(req.request.params.get('productoId')).toBe('2');
    expect(req.request.params.get('tipo')).toBe('INGRESO');expect(req.request.params.get('usuarioId')).toBe('4');expect(req.request.params.get('pagina')).toBe('1');req.flush({contenido:[]});
  });
});
