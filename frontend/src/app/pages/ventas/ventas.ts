import { Component, computed, OnInit, OnDestroy, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { Card } from '../../components/card/card';
import { VentaService } from '../../service/venta.service';
import { MercadoPagoService, PedidoSandbox, SesionSandbox } from '../../service/mercadopago.service';
import { enlaceContacto, EvaluacionPedido, TiendaService } from '../../service/tienda.service';
import { Token } from '../../service/auth/token';
import { Subscription, timer, exhaustMap, catchError, EMPTY } from 'rxjs';
import { ToastService } from '../../shared/toast/toast.service';
import { Bebida, BebidaConStock } from '../../models/producto';
import { PagoRespuesta, Venta } from '../../models/venta';

interface CarritoItem {
  bebida: Bebida;
  cantidad: number;
}

type TipoVenta = 'LOCAL' | 'RECOJO';
type TipoPago = 'EFECTIVO' | 'YAPE' | 'PLIN' | 'TRANSFERENCIA' | 'QR' | 'TARJETA';
type EstadoCobro = 'espera' | 'procesando' | 'exito' | 'error' | 'enlace';

export interface ClienteFidelizado {
  id?: number;
  dni: string;
  nombre?: string;
  visitas: number;
}

@Component({
  selector: 'app-ventas',
  standalone: true,
  imports: [CommonModule, FormsModule, Card],
  templateUrl: './ventas.html',
  styleUrl: './ventas.css',
})
export class Ventas implements OnInit, OnDestroy {
  readonly tasaIgv = signal<number | null>(null);
  errorConfiguracion = '';
  evaluandoPedido = false;
  coordinacion: EvaluacionPedido | null = null;
  private evaluacion?: Subscription;

  cargando = true;
  errorCarga = '';
  bebidas: BebidaConStock[] = [];
  busquedaBebida = '';
  categoriaSeleccionada: string | null = null;
  filtrosAbiertos = false;

  get categorias(): string[] {
    return [...new Set(this.bebidas.map((bebida) => bebida.categoria.trim()).filter(Boolean))]
      .sort((a, b) => a.localeCompare(b, 'es'));
  }

  get bebidasFiltradas(): BebidaConStock[] {
    const nombreBuscado = this.busquedaBebida.trim().toLocaleLowerCase('es');
    return this.bebidas.filter((bebida) => {
      const coincideNombre = bebida.nombre.toLocaleLowerCase('es').includes(nombreBuscado);
      const coincideCategoria =
        !this.categoriaSeleccionada ||
        bebida.categoria.trim() === this.categoriaSeleccionada;
      return coincideNombre && coincideCategoria;
    });
  }

  // ---- Fidelización de Clientes (REQ-023 / REQ-024 / REQ-025) ----
  dniCliente = '';
  clienteInfo: ClienteFidelizado | null = null;
  buscandoCliente = false;
  mensajeCliente = '';

  // ---- Carrito (estado reactivo con signals) ----
  private readonly _items = signal<CarritoItem[]>([]);
  readonly carrito = this._items.asReadonly();
  readonly cantidadTotal = computed(() => this.carrito().reduce((s, i) => s + i.cantidad, 0));
  readonly subtotal = computed(() =>
    this.carrito().reduce((suma, item) => suma + item.bebida.precio * item.cantidad, 0)
  );
  readonly igv = computed(() => this.redondear(this.subtotal() * (this.tasaIgv() ?? 0)));
  readonly total = computed(() => this.subtotal() + this.igv());

  // ---- Datos del pedido ----
  readonly mesas = [1, 2, 3, 4, 5, 6];
  mesa: number | null = null;
  tipoVenta: TipoVenta = 'RECOJO';
  preparacionMinutos: number | null = null;
  notas = '';

  // ---- Cobro (modal) ----
  cobroAbierto = false;
  estadoCobro: EstadoCobro = 'espera';
  tipoPago: TipoPago = 'EFECTIVO';
  montoRecibido: number | null = null;
  mensajeError = '';
  ventaCobrada: Venta | null = null;
  pagoCobrado: PagoRespuesta | null = null;
  readonly metodosDePago: TipoPago[] = ['EFECTIVO', 'YAPE', 'TARJETA'];
  mercadoPagoConfigurado = false;
  sesionPago: SesionSandbox | null = null;
  qrPago = '';
  mensajeEnlace = '';
  private solicitudPago: PedidoSandbox | null = null;
  private seguimientoPago?: Subscription;
  private solicitudEfectivo:{pedido:PedidoSandbox;montoRecibido:number}|null=null;

  constructor(
    private ventaService: VentaService,
    private mercadoPago: MercadoPagoService,
    private token: Token,
    private toast: ToastService,
    private tienda: TiendaService
  ) {}

  ngOnInit(): void {
    this.restaurarEfectivo();
    this.cargarMenu();
    this.cargarConfiguracion();
    this.mercadoPago.configuracion().subscribe({
      next: (config) => {
        this.mercadoPagoConfigurado = config.configurado && config.sandbox;
        this.restaurarCobro();
      },
      error: () => (this.mercadoPagoConfigurado = false),
    });
  }

  cargarConfiguracion(): void {
    this.errorConfiguracion = '';
    this.tienda.configuracion().subscribe({
      next: config => {
        this.preparacionMinutos = config.preparacionMinutos;
        this.tasaIgv.set(config.igvTasa);
      },
      error: () => this.errorConfiguracion = 'No se pudo obtener el IGV del servidor.',
    });
  }

  cargarMenu(): void {
    this.errorCarga = '';
    this.cargando = true;
    this.ventaService.menuConStock().subscribe({
      next: (menu) => {
        this.bebidas = menu;
        this.cargando = false;
      },
      error: () => {
        this.errorCarga = 'No se pudo cargar el menu de bebidas';
        this.cargando = false;
        this.toast.error(this.errorCarga);
      },
    });
  }

  // ===================== Fidelización (REQ-023, REQ-024, REQ-025) =====================

  buscarCliente(): void {
    const dni = this.dniCliente.trim();
    if (!dni || dni.length < 8) {
      this.toast.warning('Ingresa un DNI válido de 8 dígitos', 'Fidelización');
      return;
    }

    this.buscandoCliente = true;
    this.mensajeCliente = '';

    this.ventaService.buscarCliente(dni).subscribe({
      next: cliente => {
        this.clienteInfo = { ...cliente, dni };
        this.buscandoCliente = false;
      },
      error: (error: HttpErrorResponse) => {
        this.buscandoCliente = false;
        this.clienteInfo = null;
        this.mensajeCliente = error.status === 404 ? 'El cliente no está registrado en fidelización.'
          : 'No se pudo consultar al cliente.';
      },
    });
  }

  limpiarCliente(): void {
    this.dniCliente = '';
    this.clienteInfo = null;
    this.mensajeCliente = '';
  }

  // ===================== Carrito =====================

  puedeAgregar(bebidaId: number): boolean {
    const bebida = this.bebidas.find(b => b.id === bebidaId);
    const cantidad = this.carrito().find(i => i.bebida.id === bebidaId)?.cantidad ?? 0;
    return bebida?.cantidadDisponible != null && cantidad < bebida.cantidadDisponible;
  }

  get stockSinConfirmar(): boolean {
    return this.bebidas.some(b => b.cantidadDisponible === null);
  }

  get contactoCoordinacion(): string | null {
    return enlaceContacto(this.coordinacion?.contactoUrl ?? null);
  }

  agregar(bebida: Bebida): void {
    if (this.pedidoBloqueado() || this.evaluandoPedido || !this.puedeAgregar(bebida.id)) return;
    this.coordinacion = null;
    this._items.update((items) => {
      const existente = items.find((i) => i.bebida.id === bebida.id);
      if (existente) {
        return items.map((i) =>
          i.bebida.id === bebida.id ? { ...i, cantidad: i.cantidad + 1 } : i
        );
      }
      return [...items, { bebida, cantidad: 1 }];
    });
  }

  aumentar(id: number): void {
    const item = this.carrito().find(linea => linea.bebida.id === id);
    if (item) this.agregar(item.bebida);
  }

  disminuir(id: number): void {
    if (this.pedidoBloqueado() || this.evaluandoPedido) return;
    this.coordinacion = null;
    this._items.update((items) =>
      items
        .map((i) => (i.bebida.id === id ? { ...i, cantidad: i.cantidad - 1 } : i))
        .filter((i) => i.cantidad > 0)
    );
  }

  quitarLinea(id: number): void {
    if (this.pedidoBloqueado() || this.evaluandoPedido) return;
    this.coordinacion = null;
    this._items.update((items) => items.filter((i) => i.bebida.id !== id));
  }

  vaciar(): void {
    if (this.pedidoBloqueado() || this.evaluandoPedido) return;
    this.coordinacion = null;
    if (!this.carrito().length) return;
    this._items.set([]);
    this.limpiarCliente();
    this.toast.info('El pedido se descarto', 'Carrito');
  }

  cambiarTipoVenta(tipo: TipoVenta): void {
    if(this.pedidoBloqueado())return;
    this.tipoVenta = tipo;
    if (tipo === 'RECOJO') {
      this.mesa = null;
    }
  }

  seleccionarMesa(mesa: number): void {
    if(this.pedidoBloqueado())return;
    this.mesa = this.mesa === mesa ? null : mesa;
  }

  seleccionarCategoria(categoria: string | null): void {
    this.categoriaSeleccionada = categoria;
  }

  iconoCategoria(categoria: string): string {
    const nombre = categoria.toLocaleLowerCase('es');
    if (nombre.includes('cafe') || nombre.includes('café')) return '☕';
    if (nombre.includes('jugo') || nombre.includes('zumo')) return '🧃';
    if (nombre.includes('te') || nombre.includes('té')) return '🍵';
    if (nombre.includes('agua')) return '💧';
    if (nombre.includes('smoothie') || nombre.includes('batido')) return '🥤';
    return '🍹';
  }

  // ===================== Cobro (modal) =====================

  get metodosVisibles(): TipoPago[] {
    return this.metodosDePago.filter(
      (metodo) => metodo === 'EFECTIVO' || this.mercadoPagoConfigurado
    );
  }

  elegirMetodo(metodo: TipoPago): void {
    if(this.solicitudEfectivo)return;
    this.tipoPago = metodo;
    if (metodo !== 'EFECTIVO') {
      this.montoRecibido = this.redondear(this.total());
    }
  }

  abrirCobro(): void {
    if(this.estadoCobro==='procesando'){this.cobroAbierto=true;return;}
    if(this.solicitudEfectivo){this.cobroAbierto=true;this.estadoCobro='error';this.mensajeError='Hay un cobro de efectivo por recuperar. Reintenta para consultar el mismo resultado.';return;}
    if (this.sesionPago) { this.cobroAbierto = true; this.estadoCobro = 'enlace'; return; }
    if (!this.carrito().length) {
      this.toast.warning('Agrega al menos una bebida al pedido');
      return;
    }
    if (this.evaluandoPedido || this.tasaIgv() === null) return;
    if (this.carrito().some(item =>
      item.cantidad > (this.bebidas.find(b => b.id === item.bebida.id)?.cantidadDisponible ?? 0)
    )) {
      this.toast.warning('La disponibilidad cambió. Revisa las cantidades del pedido.');
      return;
    }
    const detalles = this.carrito().map(item => ({ bebidaId: item.bebida.id, cantidad: item.cantidad }));
    this.evaluandoPedido = true;
    this.coordinacion = null;
    this.evaluacion = this.tienda.evaluar(detalles).subscribe({
      next: resultado => {
        this.evaluandoPedido = false;
        if (resultado?.requiereCoordinacion) this.coordinacion = resultado;
        else this.mostrarCobroNuevo();
      },
      error: () => {
        this.evaluandoPedido = false;
        this.toast.error('No se pudo verificar si el pedido requiere coordinación.');
      },
    });
  }

  private mostrarCobroNuevo(): void {
    this.cobroAbierto = true;
    this.estadoCobro = 'espera';
    this.mensajeError = '';
    this.montoRecibido = this.redondear(this.total());
    this.ventaCobrada = null;
    this.pagoCobrado = null;
  }

  cerrarCobro(): void {
    if (this.estadoCobro === 'procesando') return;
    this.cobroAbierto = false;
  }

  vueltoPrevisto(): number {
    if (this.tipoPago !== 'EFECTIVO' || this.montoRecibido == null) return 0;
    const vuelto = this.montoRecibido - this.total();
    return vuelto > 0 ? vuelto : 0;
  }

  confirmarPago(): void {
    if (this.estadoCobro === 'procesando') return;
    if(this.solicitudEfectivo){this.confirmarEfectivo();return;}
    if (this.tipoPago !== 'EFECTIVO') { this.crearEnlace(); return; }
    this.confirmarEfectivo();
  }

  private confirmarEfectivo():void {
    if(!this.solicitudEfectivo){
      if(!this.carrito().length)return;
      this.solicitudEfectivo={pedido:{solicitudId:crypto.randomUUID(),mesa:this.mesa??undefined,tipoVenta:this.tipoVenta,
        notas:this.notas.trim()||undefined,detalles:this.carrito().map(i=>({bebidaId:i.bebida.id,cantidad:i.cantidad}))},montoRecibido:this.montoRecibido??0};
      sessionStorage.setItem(`mf-efectivo-${this.token.getDni()}`,JSON.stringify(this.solicitudEfectivo));
    }
    this.estadoCobro='procesando';this.cobroAbierto=true;
    this.ventaService.efectivo(this.solicitudEfectivo.pedido,this.solicitudEfectivo.montoRecibido).subscribe({
      next:r=>{this.pagoCobrado=r;this.estadoCobro='exito';this.vaciarSilenciosamente();sessionStorage.removeItem(`mf-efectivo-${this.token.getDni()}`);this.solicitudEfectivo=null;},
      error:e=>{if(e instanceof HttpErrorResponse&&e.status===400){sessionStorage.removeItem(`mf-efectivo-${this.token.getDni()}`);this.solicitudEfectivo=null;}this.fallarCobro(e);},
    });
  }
  private restaurarEfectivo():void {
    try{this.solicitudEfectivo=JSON.parse(sessionStorage.getItem(`mf-efectivo-${this.token.getDni()}`)??'null');
      if(this.solicitudEfectivo)this.confirmarEfectivo();
    }catch{sessionStorage.removeItem(`mf-efectivo-${this.token.getDni()}`);}
  }

  private get almacenamientoCobro(): string { return `mf-checkout-${this.token.getDni()}`; }

  crearEnlace(): void {
    if(this.solicitudEfectivo){this.abrirCobro();return;}
    if (this.sesionPago) { this.estadoCobro='enlace'; return; }
    if (!this.solicitudPago) {
      if (!this.carrito().length) return;
      this.solicitudPago={solicitudId:crypto.randomUUID(),mesa:this.mesa ?? undefined,tipoVenta:this.tipoVenta,
        notas:this.notas.trim() || undefined,detalles:this.carrito().map(i=>({bebidaId:i.bebida.id,cantidad:i.cantidad}))};
      // Se guarda ANTES del HTTP: si se pierde la respuesta se reutiliza la misma solicitud.
      sessionStorage.setItem(this.almacenamientoCobro,JSON.stringify({pedido:this.solicitudPago}));
    }
    this.estadoCobro='procesando'; this.cobroAbierto=true; this.mensajeError='';
    this.mercadoPago.crear(this.solicitudPago).subscribe({
      next:s=>this.recibirSesion(s),error:e=>this.fallarCobro(e),
    });
  }
  private recibirSesion(s: SesionSandbox): void {
    this.sesionPago=s; this.estadoCobro='enlace'; this.cobroAbierto=true;
    sessionStorage.setItem(this.almacenamientoCobro,JSON.stringify({pedido:this.solicitudPago,sesionId:s.sesionId}));
    this._items.set([]);
    void import('qrcode').then(modulo=>(modulo.default ?? modulo).toDataURL(s.urlPago,{width:260,margin:2})).then(url=>this.qrPago=url)
      .catch(()=>this.mensajeEnlace='El QR no se pudo generar; utiliza el enlace.');
    this.seguimientoPago?.unsubscribe();
    if (s.estadoVenta==='PENDIENTE') this.seguimientoPago=timer(4000,5000).pipe(
      exhaustMap(()=>this.mercadoPago.caja(s.sesionId).pipe(catchError(()=>EMPTY)))
    ).subscribe(actualizada=>{
      this.sesionPago=actualizada;
      if (actualizada.estadoVenta!=='PENDIENTE') {
        this.seguimientoPago?.unsubscribe(); sessionStorage.removeItem(this.almacenamientoCobro);
        if (actualizada.estadoVenta==='PAGADO') this.toast.success('Mercado Pago confirmo el pago de prueba.','Pago confirmado');
      }
    });
  }
  private restaurarCobro(): void {
    try {
      const guardado=JSON.parse(sessionStorage.getItem(this.almacenamientoCobro) ?? 'null');
      if (!guardado) return;
      this.solicitudPago=guardado.pedido ?? null;
      if (guardado.sesionId) this.mercadoPago.caja(guardado.sesionId).subscribe({next:s=>this.recibirSesion(s),
        error:()=>{this.mensajeEnlace='No se pudo recuperar el cobro. Recarga para reintentar.';}});
      else if (this.solicitudPago && this.mercadoPagoConfigurado) this.crearEnlace();
    } catch { sessionStorage.removeItem(this.almacenamientoCobro); }
  }
  async copiarEnlace(): Promise<void> {
    if (!this.sesionPago) return;
    try { await navigator.clipboard.writeText(this.sesionPago.urlPago); this.mensajeEnlace='Enlace copiado'; }
    catch { this.mensajeEnlace='Selecciona y copia el enlace que aparece debajo del QR.'; }
  }
  renovarEnlace(): void {
    if (!this.sesionPago) return;
    this.mercadoPago.renovar(this.sesionPago.sesionId).subscribe({next:s=>this.recibirSesion(s),error:e=>this.mensajeEnlace=this.mensajeDe(e)});
  }
  cancelarEnlace(): void {
    if (!this.sesionPago || !confirm('Cancelar este pedido de prueba y devolver sus ingredientes al inventario?')) return;
    this.mercadoPago.cancelar(this.sesionPago.sesionId).subscribe({next:s=>this.recibirSesion(s),error:e=>this.mensajeEnlace=this.mensajeDe(e)});
  }

  private fallarCobro(error: Error | HttpErrorResponse): void {
    this.estadoCobro = 'error';
    this.mensajeError = this.mensajeDe(error);
    if (error instanceof HttpErrorResponse && error.status === 409) {
      this.toast.warning(this.mensajeError || 'Revisa la disponibilidad y el estado del pedido.', 'Conflicto de pedido');
    } else {
      this.toast.error(this.mensajeError, 'Cobro');
    }
  }

  nuevoPedido(): void {
    if(this.solicitudEfectivo)return;
    if(this.solicitudPago&&!this.sesionPago)return;
    if (this.sesionPago?.estadoVenta === 'PENDIENTE') return;
    this.seguimientoPago?.unsubscribe(); sessionStorage.removeItem(this.almacenamientoCobro);
    this.sesionPago=null; this.solicitudPago=null; this.qrPago=''; this.mensajeEnlace='';
    this.ventaCobrada = null;
    this.pagoCobrado = null;
    this.estadoCobro = 'espera';
    this.mensajeError = '';
    this.notas = '';
    this.mesa = null;
    this.limpiarCliente();
    this.cobroAbierto = false;
  }

  private pedidoBloqueado():boolean {
    if(this.solicitudEfectivo||this.sesionPago||this.solicitudPago){this.abrirCobro();return true;}
    return false;
  }

  private vaciarSilenciosamente(): void {
    this._items.set([]);
    this.limpiarCliente();
  }

  rastrearLinea(_: number, item: CarritoItem): number {
    return item.bebida.id;
  }

  private mensajeDe(error: Error | HttpErrorResponse): string {
    if (error instanceof HttpErrorResponse) {
      const cuerpo = error.error;
      if (cuerpo && typeof cuerpo === 'object' && 'message' in cuerpo) {
        return String((cuerpo as { message: unknown }).message);
      }
      return String(cuerpo ?? error.message);
    }
    return error.message;
  }

  private redondear(monto: number): number {
    return Math.round(monto * 100) / 100;
  }
  ngOnDestroy(): void {
    this.evaluacion?.unsubscribe();
    this.seguimientoPago?.unsubscribe();
  }
}
