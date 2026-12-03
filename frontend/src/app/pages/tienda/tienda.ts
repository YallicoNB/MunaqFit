import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import { BebidaPublica, ConfiguracionTienda, PedidoWeb, TiendaService } from '../../service/tienda.service';

@Component({ selector: 'app-tienda', standalone: true, imports: [CommonModule, FormsModule, RouterLink], templateUrl: './tienda.html', styleUrl: './tienda.css' })
export class Tienda implements OnInit {
  bebidas: BebidaPublica[] = [];
  config: ConfiguracionTienda | null = null;
  cantidades: Record<number, number> = {};
  nombre = ''; celular = ''; email = ''; notas = '';
  cargando = true; enviando = false; error = '';
  pendiente: PedidoWeb | null = null;
  revisionPermitida=false;
  private readonly clave = 'mf-pedido-web-pendiente';
  constructor(public tienda: TiendaService, private router: Router) {}
  ngOnInit(): void {
    const perfil = this.tienda.sesion?.cliente;
    if (perfil) { this.nombre = perfil.nombre; this.celular = perfil.celular; this.email = perfil.email; }
    try { this.pendiente = JSON.parse(sessionStorage.getItem(this.clave) ?? 'null') as PedidoWeb | null; } catch { sessionStorage.removeItem(this.clave); }
    this.cargar();
  }
  cargar(): void {
    this.cargando = true; this.error = '';
    forkJoin({ bebidas: this.tienda.catalogo(), config: this.tienda.configuracion() }).subscribe({
      next: r => { this.bebidas = r.bebidas; this.config = r.config;this.cantidades=Object.fromEntries(r.bebidas.map(b=>[b.id,Math.min(this.cantidad(b),b.cantidadDisponible)])); this.cargando = false; },
      error: () => { this.error = 'No pudimos cargar el catálogo. Intenta nuevamente.'; this.cargando = false; },
    });
  }
  cantidad(b: BebidaPublica): number { return this.cantidades[b.id] ?? 0; }
  cambiar(b: BebidaPublica, diferencia: number): void {
    if (this.enviando || this.pendiente) return;
    this.cantidades = { ...this.cantidades, [b.id]: Math.max(0, Math.min(b.cantidadDisponible, this.cantidad(b) + diferencia)) };
  }
  get subtotal(): number { return this.bebidas.reduce((s, b) => s + b.precio * this.cantidad(b), 0); }
  get igv(): number { return Math.round(this.subtotal * (this.config?.igvTasa ?? 0.18) * 100) / 100; }
  get total(): number { return this.subtotal + this.igv; }
  confirmar(): void {
    if (this.enviando) return;
    if (!this.pendiente) {
      if (!this.subtotal || !this.nombre.trim() || !/^9\d{8}$/.test(this.celular)) return;
      this.pendiente = { solicitudId: crypto.randomUUID(), nombre: this.nombre.trim(), celular: this.celular,
        email: this.email.trim() || undefined, notas: this.notas.trim() || undefined,
        detalles: this.bebidas.filter(b => this.cantidad(b) > 0).map(b => ({ bebidaId: b.id, cantidad: this.cantidad(b) })) };
      sessionStorage.setItem(this.clave, JSON.stringify(this.pendiente));
    }
    this.enviando = true; this.error = '';
    this.tienda.crear(this.pendiente).subscribe({
      next: s => { sessionStorage.removeItem(this.clave); void this.router.navigate(['/pagar', s.urlPago.split('/').pop()]); },
      error: e => { this.error = e.error?.message ?? 'No se pudo confirmar. Reintenta para recuperar el mismo pedido.'; this.enviando = false;this.revisionPermitida=e.status===400||e.status===422; },
    });
  }
  revisar():void{if(!this.revisionPermitida)return;sessionStorage.removeItem(this.clave);this.pendiente=null;this.revisionPermitida=false;this.cargar();}
}
