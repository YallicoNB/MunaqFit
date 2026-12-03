import { Component,OnInit,OnDestroy } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { timer,Subscription,exhaustMap,catchError,EMPTY } from 'rxjs';
import { PreparacionService,PedidoPreparacion,EstadoPreparacion } from '../../service/preparacion.service';
import { Token } from '../../service/auth/token';
import { TiendaService } from '../../service/tienda.service';
import { FechaLimaPipe } from '../../shared/fecha-lima.pipe';
@Component({selector:'app-preparacion',standalone:true,imports:[CommonModule,FormsModule,FechaLimaPipe],templateUrl:'./preparacion.html',styleUrl:'../tienda/tienda.css'})
export class Preparacion implements OnInit,OnDestroy {
  pedidos:PedidoPreparacion[]=[];error='';cargando=true;minutos=10;guardando=false;ocupados=new Set<number>();private poll?:Subscription;
  constructor(private servicio:PreparacionService,public token:Token,private tienda:TiendaService){}
  ngOnInit():void{
    this.tienda.configuracion().subscribe({next:c=>this.minutos=c.preparacionMinutos});
    this.poll=timer(0,5000).pipe(exhaustMap(()=>this.servicio.cola().pipe(catchError(()=>{this.error='No se pudo actualizar la cola. Se volverá a intentar.';this.cargando=false;return EMPTY;}))))
      .subscribe(p=>{this.pedidos=p;this.cargando=false;this.error='';});
  }
  siguiente(p:PedidoPreparacion):EstadoPreparacion|null{return ({POR_PREPARAR:'EN_PREPARACION',EN_PREPARACION:'LISTO',LISTO:'ENTREGADO'} as Partial<Record<EstadoPreparacion,EstadoPreparacion>>)[p.estadoPreparacion]??null;}
  avanzar(p:PedidoPreparacion):void{const estado=this.siguiente(p);if(!estado||this.ocupados.has(p.ventaId))return;this.ocupados.add(p.ventaId);
    this.servicio.avanzar(p,estado).subscribe({next:n=>{this.pedidos=this.pedidos.map(v=>v.ventaId===n.ventaId?n:v).filter(v=>v.estadoPreparacion!=='ENTREGADO');this.ocupados.delete(p.ventaId);},error:e=>{this.error=e.error?.message??'No se pudo actualizar el pedido.';this.ocupados.delete(p.ventaId);}});
  }
  guardarTiempo():void{if(this.guardando)return;this.guardando=true;this.servicio.tiempo(this.minutos).subscribe({next:()=>{this.guardando=false;this.error='';},error:e=>{this.guardando=false;this.error=e.error?.message??'No se pudo guardar.';}});}
  ngOnDestroy():void{this.poll?.unsubscribe();}
}
