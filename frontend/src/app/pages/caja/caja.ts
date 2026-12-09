import { HttpErrorResponse } from '@angular/common/http';
import { DecimalPipe } from '@angular/common';
import { Component, OnInit } from '@angular/core';
import { FormsModule, NgForm } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { endpointPendiente, mensajeApi } from '../../core/error-api';
import { AperturaCaja, CajaService, CierreCaja, TurnoCaja } from '../../service/caja.service';
import { Token } from '../../service/auth/token';
import { FechaLimaPipe } from '../../shared/fecha-lima.pipe';

type MovimientoPendiente =
  | { tipo: 'apertura'; datos: AperturaCaja }
  | { tipo: 'cierre'; turnoId: number; datos: CierreCaja };

@Component({
  selector: 'app-caja',
  imports: [FormsModule, DecimalPipe, FechaLimaPipe, RouterLink],
  templateUrl: './caja.html',
})
export class Caja implements OnInit {
  turno: TurnoCaja | null = null;
  ultimoCierre: TurnoCaja | null = null;
  pendiente: MovimientoPendiente | null = null;
  inicial: number | null = null;
  contado: number | null = null;
  observacion = '';
  cargando = true;
  disponible = false;
  guardando = false;
  error = '';
  mensaje = '';

  constructor(private caja: CajaService, private token: Token) {}

  private get clave(): string {
    return `mf-turno-pendiente-${this.token.getDni()}`;
  }

  ngOnInit(): void {
    try {
      this.pendiente = JSON.parse(sessionStorage.getItem(this.clave) ?? 'null') as MovimientoPendiente | null;
    } catch {
      sessionStorage.removeItem(this.clave);
    }
    this.cargar();
  }

  cargar(): void {
    this.cargando = true;
    this.error = '';
    this.caja.actual().subscribe({
      next: turno => {
        this.turno = turno;
        this.disponible = true;
        this.cargando = false;
      },
      error: error => {
        this.disponible = false;
        this.cargando = false;
        this.error = endpointPendiente(error)
          ? 'Caja por turnos todavía no está habilitada en este servidor.'
          : mensajeApi(error, 'No se pudo consultar el turno.');
      },
    });
  }

  abrir(formulario: NgForm): void {
    formulario.form.markAllAsTouched();
    if (formulario.invalid || this.turno || this.inicial === null || this.pendiente) return;
    this.enviar({ tipo: 'apertura', datos: { solicitudId: crypto.randomUUID(), efectivoInicial: this.inicial } });
  }

  cerrar(formulario: NgForm): void {
    formulario.form.markAllAsTouched();
    if (formulario.invalid || !this.turno || this.contado === null || this.pendiente) return;
    this.enviar({
      tipo: 'cierre', turnoId: this.turno.id,
      datos: { solicitudId: crypto.randomUUID(), efectivoContado: this.contado,
        observacion: this.observacion.trim() || undefined },
    });
  }

  reintentar(): void {
    if (this.pendiente) this.enviar(this.pendiente);
  }

  private enviar(movimiento: MovimientoPendiente): void {
    if (this.guardando || !this.disponible) return;
    this.guardando = true;
    this.error = '';
    this.mensaje = '';
    this.pendiente = movimiento;
    sessionStorage.setItem(this.clave, JSON.stringify(movimiento));
    const solicitud = movimiento.tipo === 'apertura'
      ? this.caja.abrir(movimiento.datos)
      : this.caja.cerrar(movimiento.turnoId, movimiento.datos);
    solicitud.subscribe({
      next: turno => {
        this.confirmarRespuesta();
        if (turno.estado === 'ABIERTO') {
          this.turno = turno;
          this.ultimoCierre = null;
          this.mensaje = 'Turno abierto.';
        } else {
          this.turno = null;
          this.ultimoCierre = turno;
          this.mensaje = 'Turno cerrado.';
        }
        this.inicial = null;
        this.contado = null;
        this.observacion = '';
      },
      error: error => {
        this.guardando = false;
        if (error instanceof HttpErrorResponse && [400, 403, 404, 405, 409, 422].includes(error.status)) {
          this.confirmarRespuesta();
        }
        this.error = mensajeApi(error, 'No se pudo confirmar la operación. Consulta de nuevo con la misma solicitud.');
      },
    });
  }

  private confirmarRespuesta(): void {
    this.guardando = false;
    this.pendiente = null;
    sessionStorage.removeItem(this.clave);
  }
}
