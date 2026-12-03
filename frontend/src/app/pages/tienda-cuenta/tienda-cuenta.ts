import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { TiendaService } from '../../service/tienda.service';
import { SesionSandbox } from '../../service/mercadopago.service';
@Component({ selector:'app-tienda-cuenta',standalone:true,imports:[CommonModule,FormsModule,RouterLink],
  templateUrl:'./tienda-cuenta.html',styleUrl:'../tienda/tienda.css' })
export class TiendaCuenta implements OnInit {
  registro=false;nombre='';celular='';email='';password='';fechaNacimiento='';error='';cargando=false;
  pedidos:SesionSandbox[]=[];
  constructor(public tienda:TiendaService){}
  ngOnInit():void{if(this.tienda.sesion)this.cargarPedidos();}
  confirmar():void{
    if(this.cargando)return;this.cargando=true;this.error='';
    const operacion=this.registro?this.tienda.registrar({nombre:this.nombre,celular:this.celular,email:this.email,password:this.password,
      fechaNacimiento:this.fechaNacimiento||undefined}):this.tienda.entrar(this.email,this.password);
    operacion.subscribe({next:()=>{this.password='';this.cargando=false;this.cargarPedidos();},error:e=>{this.error=e.error?.message??'No se pudo iniciar la sesión.';this.cargando=false;}});
  }
  cargarPedidos():void{this.tienda.pedidos().subscribe({next:p=>this.pedidos=p,error:e=>this.error=e.error?.message??'No se pudo consultar los pedidos.'});}
  salir():void{this.cargando=true;this.tienda.salir().subscribe({next:()=>{this.pedidos=[];this.cargando=false;},error:()=>{this.error='No se pudo cerrar la sesión en el servidor. Reintenta.';this.cargando=false;}});}
  token(s:SesionSandbox):string{return s.urlPago.split('/').pop()??'';}
}
