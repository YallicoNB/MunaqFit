import { DecimalPipe } from '@angular/common';
import { Component, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { endpointPendiente, mensajeApi } from '../../core/error-api';
import { PageResponse } from '../../models/admin';
import { CajaService, FiltrosCaja, TurnoCaja } from '../../service/caja.service';
import { FechaLimaPipe } from '../../shared/fecha-lima.pipe';

@Component({
  selector: 'app-caja-admin',
  imports: [FormsModule, RouterLink, DecimalPipe, FechaLimaPipe],
  templateUrl: './caja-admin.html',
})
export class CajaAdmin implements OnInit {
  resultado: PageResponse<TurnoCaja> | null = null;
  filtros: FiltrosCaja = { desde: '', hasta: '', usuarioId: null };
  filtrosAplicados = { ...this.filtros };
  cargando = false;
  error = '';

  constructor(private caja: CajaService) {}

  ngOnInit(): void {
    this.cargar(0);
  }

  buscar(): void {
    if (this.filtros.hasta && this.filtros.desde > this.filtros.hasta) {
      this.error = 'La fecha final debe ser igual o posterior a la inicial.';
      return;
    }
    this.filtrosAplicados = { ...this.filtros };
    this.cargar(0);
  }

  cargar(indice: number): void {
    if (this.cargando) return;
    this.cargando = true;
    this.error = '';
    this.caja.historial(indice, this.filtrosAplicados).subscribe({
      next: resultado => {
        this.resultado = resultado;
        this.cargando = false;
      },
      error: error => {
        this.error = endpointPendiente(error) ? 'El historial de caja todavía no está disponible.'
          : mensajeApi(error, 'No se pudo cargar el historial.');
        this.cargando = false;
      },
    });
  }
}
