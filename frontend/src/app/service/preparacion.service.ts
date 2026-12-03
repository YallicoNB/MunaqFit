import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { API_URL } from '../core/api';
import { Observable } from 'rxjs';
export type EstadoPreparacion='NO_INICIADO'|'POR_PREPARAR'|'EN_PREPARACION'|'LISTO'|'ENTREGADO';
export interface PedidoPreparacion {
  ventaId:number;numeroPedido:string;tipoVenta:string;mesa:number|null;estadoPreparacion:EstadoPreparacion;
  preparacionMinutos:number;listoEstimadoEn:string|null;contactoNombre:string|null;notas:string|null;
  items:{nombre:string;cantidad:number;subtotal:number}[];
}
@Injectable({providedIn:'root'})
export class PreparacionService {
  constructor(private http:HttpClient){}
  cola():Observable<PedidoPreparacion[]>{return this.http.get<PedidoPreparacion[]>(`${API_URL}/empleado/preparacion`);}
  avanzar(p:PedidoPreparacion,estado:EstadoPreparacion):Observable<PedidoPreparacion>{return this.http.put<PedidoPreparacion>(`${API_URL}/empleado/preparacion/${p.ventaId}`,{estado,estadoAnterior:p.estadoPreparacion});}
  tiempo(minutos:number):Observable<unknown>{return this.http.put(`${API_URL}/admin/configuracion/preparacion`,{minutos});}
}
