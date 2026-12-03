import { Component, OnDestroy, OnInit, AfterViewChecked, ChangeDetectorRef } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';
import { firstValueFrom, Subscription, timer, exhaustMap, catchError, EMPTY } from 'rxjs';
import { CardAdditionalData, CardFormData, MercadoPagoService, PagoSandbox, SesionSandbox } from '../../service/mercadopago.service';
import { RouterLink } from '@angular/router';
import { FechaLimaPipe } from '../../shared/fecha-lima.pipe';

@Component({
  selector: 'app-pago-publico', standalone: true, imports: [CommonModule, FormsModule,RouterLink,FechaLimaPipe],
  templateUrl: './pago-publico.html', styleUrl: './pago-publico.css',
})
export class PagoPublico implements OnInit, OnDestroy, AfterViewChecked {
  sesion: SesionSandbox | null = null;
  cargando = true;
  enviando = false;
  error = '';
  metodo: 'YAPE' | 'TARJETA' = 'YAPE';
  celular = '111111111';
  otp = '123456';
  email = 'test_payer@example.com';
  tarjetaCargando = false;
  tarjetaError = false;
  private token = '';
  private poll?: Subscription;
  private brick?: { unmount(): Promise<void> };
  private montando = false;
  private destruido = false;

  constructor(private route: ActivatedRoute, private mp: MercadoPagoService, private cdr: ChangeDetectorRef) {}
  ngOnInit(): void {
    this.token = this.route.snapshot.paramMap.get('token') ?? '';
    if (!/^[a-f0-9]{64}$/.test(this.token)) { this.error = 'El enlace de pago no es valido.'; this.cargando = false; return; }
    this.mp.consultar(this.token).subscribe({ next: s => { this.actualizar(s); this.cargando=false; },
      error: e => { this.error=this.mensaje(e); this.cargando=false; } });
    this.poll = timer(5000,5000).pipe(exhaustMap(() => {
      const seguimiento=this.tieneSeguimiento&&this.sesion?.estadoPreparacion!=='ENTREGADO';
      if ((!this.pendiente&&!seguimiento) || this.enviando) return EMPTY;
      return this.mp.sincronizar(this.token).pipe(catchError(() => EMPTY));
    })).subscribe(s => this.actualizar(s));
  }
  ngAfterViewChecked(): void {
    if (this.metodo === 'TARJETA' && this.puedePagar && !this.brick && !this.montando && !this.tarjetaError) {
      this.montando = true;
      // El contenedor del Brick ya esta en el DOM despues del cambio de metodo.
      queueMicrotask(() => { if (!this.destruido) void this.montarTarjeta(); });
    }
  }
  get pendiente(): boolean { return !!this.sesion?.intento && ['PROCESANDO','PENDIENTE'].includes(this.sesion.intento.estado); }
  get tieneSeguimiento():boolean { return this.sesion?.estadoVenta==='PAGADO'&&!!this.sesion.estadoPreparacion&&this.sesion.estadoPreparacion!=='NO_INICIADO'; }
  get puedePagar(): boolean { return !!this.sesion && !this.sesion.expirada && this.sesion.estadoVenta === 'PENDIENTE' && !this.pendiente; }
  async seleccionar(metodo: 'YAPE' | 'TARJETA'): Promise<void> {
    if (this.enviando || this.metodo === metodo) return;
    await this.desmontar(); this.metodo=metodo; this.error=''; this.tarjetaError=false;
  }
  async pagarYape(): Promise<void> {
    if (!this.puedePagar || this.enviando || !this.sesion) return;
    if (!/^11111111[1-8]$/.test(this.celular) || this.otp !== '123456') {
      this.error='Usa un celular ficticio de la lista y el codigo de prueba 123456.'; return;
    }
    this.enviando=true; this.error='';
    try {
      const cliente = await this.mp.cliente(this.sesion.publicKey);
      const token = await cliente.yape({phoneNumber:this.celular,otp:this.otp}).create();
      await this.enviar({intentoId:crypto.randomUUID(),metodo:'YAPE',token:token.id,email:this.email,celular:this.celular});
    } catch(e) { this.error=this.mensaje(e); }
    finally { this.enviando=false; this.refrescar(); }
  }
  private async montarTarjeta(): Promise<void> {
    if (!this.sesion) return;
    this.tarjetaCargando=true; this.cdr.detectChanges();
    try {
      const cliente = await this.mp.cliente(this.sesion.publicKey);
      if (this.destruido || this.metodo!=='TARJETA') return;
      this.brick = await cliente.bricks().create('cardPayment','mp-card-payment',{
        initialization:{ amount:this.sesion.total },
        callbacks:{ onReady:()=> { this.tarjetaCargando=false; this.refrescar(); },
          onSubmit:(datos:CardFormData, adicionales:CardAdditionalData)=>this.pagarTarjeta(datos, adicionales),
          onError:()=>{ this.error='No se pudo preparar el formulario. Cambia a Yape y vuelve a Tarjeta para reintentar.'; this.tarjetaError=true; this.tarjetaCargando=false; this.refrescar(); } },
      });
      if (this.destruido || this.metodo!=='TARJETA' || !this.puedePagar) await this.desmontar();
    } catch(e) { this.error=this.mensaje(e); this.tarjetaError=true; this.tarjetaCargando=false; }
    finally { this.montando=false; this.refrescar(); }
  }
  private async pagarTarjeta(datos: CardFormData, adicionales: CardAdditionalData): Promise<void> {
    if (!this.puedePagar || this.enviando) return;
    this.enviando=true; this.error='';
    try {
      await this.enviar({intentoId:crypto.randomUUID(),metodo:'TARJETA',token:datos.token,email:datos.payer.email,
        paymentMethodId:datos.payment_method_id,paymentTypeId:adicionales.paymentTypeId,
        documentoTipo:datos.payer.identification?.type,documentoNumero:datos.payer.identification?.number,cuotas:datos.installments});
      if (this.sesion?.intento?.estado === 'RECHAZADO') throw new Error(this.sesion.intento.mensaje);
    } catch(e) { this.error=this.mensaje(e); throw e; }
    finally { this.enviando=false; this.refrescar(); }
  }
  private async enviar(pago: PagoSandbox): Promise<void> {
    try { this.actualizar(await firstValueFrom(this.mp.pagar(this.token,pago))); }
    catch(error) {
      // Una respuesta perdida no es un rechazo. Primero recuperar el resultado ya guardado.
      try { this.actualizar(await firstValueFrom(this.mp.sincronizar(this.token))); } catch { /* conserva el primer error */ }
      if (this.sesion?.estadoVenta !== 'PAGADO' && !this.pendiente) throw error;
    }
  }
  async comprobar(): Promise<void> {
    this.enviando=true;
    try { this.actualizar(await firstValueFrom(this.mp.sincronizar(this.token))); this.error=''; }
    catch(e) { this.error=this.mensaje(e); }
    finally { this.enviando=false; }
  }
  private actualizar(s: SesionSandbox): void {
    this.sesion=s;
    if (!this.puedePagar) void this.desmontar();
  }
  private async desmontar(): Promise<void> {
    const brick=this.brick; this.brick=undefined; this.montando=false;
    if (brick) await brick.unmount().catch(()=>{});
  }
  private mensaje(e: unknown): string {
    const err=e as {error?:{message?:string};message?:string};
    return err?.error?.message ?? err?.message ?? 'No pudimos completar la consulta. Comprueba tu conexion y el estado del pedido.';
  }
  private refrescar(): void { if (!this.destruido) this.cdr.detectChanges(); }
  ngOnDestroy(): void { this.destruido=true; this.poll?.unsubscribe(); void this.desmontar(); }
}
