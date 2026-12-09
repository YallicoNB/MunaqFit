import { Component, DestroyRef, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { catchError, forkJoin, of } from 'rxjs';
import { mensajeApi } from '../../core/error-api';
import {
  BeneficiosCliente, BebidaPublica, ConfiguracionTienda, DetallePedidoWeb, enlaceContacto,
  EvaluacionPedido, PedidoWeb, TerminosTienda, TiendaService,
} from '../../service/tienda.service';
import { FechaLimaPipe } from '../../shared/fecha-lima.pipe';

@Component({
  selector: 'app-tienda',
  imports: [CommonModule, FormsModule, RouterLink, FechaLimaPipe],
  templateUrl: './tienda.html',
  styleUrl: './tienda.css',
})
export class Tienda implements OnInit {
  bebidas: BebidaPublica[] = [];
  config: ConfiguracionTienda | null = null;
  cantidades: Record<number, number> = {};
  nombre = '';
  celular = '';
  email = '';
  notas = '';
  cargando = true;
  enviando = false;
  error = '';
  pendiente: PedidoWeb | null = null;
  revisionPermitida = false;
  beneficios: BeneficiosCliente | null = null;
  terminos: TerminosTienda | null = null;
  aceptaTerminos = false;
  errorTerminos = '';
  coordinacion: EvaluacionPedido | null = null;
  private readonly clave = 'mf-pedido-web-pendiente';
  constructor(public tienda: TiendaService, private router: Router, private destroyRef?: DestroyRef) {}

  ngOnInit(): void {
    const perfil = this.tienda.sesion?.cliente;
    if (perfil) {
      this.nombre = perfil.nombre;
      this.celular = perfil.celular;
      this.email = perfil.email;
    }
    try {
      this.pendiente = JSON.parse(sessionStorage.getItem(this.clave) ?? 'null') as PedidoWeb | null;
    } catch {
      sessionStorage.removeItem(this.clave);
    }
    if (perfil) this.tienda.beneficios().subscribe({ next: b => this.beneficios = b, error: () => this.beneficios = null });
    this.cargar();
  }

  cargar(): void {
    this.cargando = true;
    this.error = '';
    this.errorTerminos = '';
    forkJoin({
      bebidas: this.tienda.catalogo(),
      config: this.tienda.configuracion(),
      terminos: this.tienda.terminos().pipe(catchError(() => {
        this.errorTerminos = 'No se pudieron consultar los términos. Reintenta para continuar.';
        return of(null);
      })),
    }).subscribe({
      next: ({ bebidas, config, terminos }) => {
        if (this.terminos?.version !== terminos?.version) this.aceptaTerminos = false;
        this.bebidas = bebidas;
        this.config = config;
        this.terminos = terminos;
        this.cantidades = Object.fromEntries(bebidas.map(b => [
          b.id, b.disponible ? Math.min(this.cantidad(b), b.cantidadDisponible) : 0,
        ]));
        this.cargando = false;
      },
      error: () => {
        this.error = 'No pudimos cargar el catálogo. Intenta nuevamente.';
        this.cargando = false;
      },
    });
  }

  cantidad(bebida: BebidaPublica): number {
    return this.cantidades[bebida.id] ?? 0;
  }

  cambiar(bebida: BebidaPublica, diferencia: number): void {
    if (this.enviando || this.pendiente || (diferencia > 0 && !bebida.disponible)) return;
    const cantidad = Math.max(0, Math.min(bebida.cantidadDisponible, this.cantidad(bebida) + diferencia));
    this.cantidades = { ...this.cantidades, [bebida.id]: cantidad };
    this.coordinacion = null;
  }

  get subtotal(): number {
    return this.bebidas.reduce((suma, bebida) => suma + bebida.precio * this.cantidad(bebida), 0);
  }

  get descuento(): number { return Math.round(this.subtotal * (this.beneficios?.porcentaje ?? 0)) / 100; }

  get igv(): number {
    return Math.round((this.subtotal - this.descuento) * (this.config?.igvTasa ?? 0) * 100) / 100;
  }

  get total(): number {
    return this.subtotal - this.descuento + this.igv;
  }

  get contactoCoordinacion(): string | null {
    return enlaceContacto(this.coordinacion?.contactoUrl ?? null);
  }

  confirmar(): void {
    if (this.enviando) return;
    if (this.pendiente) {
      this.enviar(this.pendiente);
      return;
    }
    if (!this.subtotal || !this.nombre.trim() || !/^9\d{8}$/.test(this.celular) ||
      this.errorTerminos || (this.terminos && !this.aceptaTerminos)) return;

    const detalles: DetallePedidoWeb[] = this.bebidas.filter(b => this.cantidad(b) > 0).map(b => ({
      bebidaId: b.id, cantidad: this.cantidad(b),
    }));
    const datos = {
      nombre: this.nombre.trim(),
      celular: this.celular,
      email: this.email.trim() || undefined,
      notas: this.notas.trim() || undefined,
      detalles,
      ...(this.terminos ? { terminosVersion: this.terminos.version, aceptaTerminos: this.aceptaTerminos } : {}),
    };
    this.enviando = true;
    this.error = '';
    this.coordinacion = null;
    const evaluacion = this.tienda.evaluar(detalles);
    (this.destroyRef ? evaluacion.pipe(takeUntilDestroyed(this.destroyRef)) : evaluacion).subscribe({
      next: resultado => {
        if (resultado?.requiereCoordinacion) {
          this.coordinacion = resultado;
          this.enviando = false;
          return;
        }
        const pedido = { ...datos, solicitudId: crypto.randomUUID() };
        this.pendiente = pedido;
        sessionStorage.setItem(this.clave, JSON.stringify(pedido));
        this.enviar(pedido);
      },
      error: error => {
        this.error = mensajeApi(error, 'No se pudo verificar si el pedido requiere coordinación.');
        this.enviando = false;
      },
    });
  }

  private enviar(pedido: PedidoWeb): void {
    this.enviando = true;
    this.error = '';
    this.tienda.crear(pedido).subscribe({
      next: sesion => {
        sessionStorage.removeItem(this.clave);
        void this.router.navigate(['/pagar', sesion.urlPago.split('/').pop()]);
      },
      error: error => {
        this.error = mensajeApi(error, 'No se pudo confirmar. Reintenta para recuperar el mismo pedido.');
        this.enviando = false;
        this.revisionPermitida = error.status === 400 || error.status === 422;
      },
    });
  }

  revisar(): void {
    if (!this.revisionPermitida || this.enviando) return;
    sessionStorage.removeItem(this.clave);
    this.pendiente = null;
    this.revisionPermitida = false;

    this.cargar();
  }
}
