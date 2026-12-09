import { Component, OnInit } from '@angular/core';
import { CommonModule, DecimalPipe } from '@angular/common';
import { VentaService } from '../../service/venta.service';
import { DetalleVentaRespuesta, Venta } from '../../models/venta';
import { TicketOrden } from './ticket-orden';
import { FechaLimaPipe } from '../../shared/fecha-lima.pipe';

@Component({
  selector: 'app-ordenes',
  imports: [CommonModule, DecimalPipe, FechaLimaPipe, TicketOrden],
  templateUrl: './ordenes.html',
  styleUrl: './ordenes.css',
})
export class Ordenes implements OnInit {
  ordenes: Venta[] = [];
  cargando = true;
  error = '';

  ordenAbierta: Venta | null = null;
  detalle: DetalleVentaRespuesta[] = [];
  cargandoDetalle = false;
  errorDetalle = '';

  constructor(private ventaService: VentaService) {}

  ngOnInit(): void {
    this.cargar();
  }

  cargar(): void {
    this.error = '';
    this.cargando = true;
    this.ventaService.historial().subscribe({
      next: (ordenes) => {
        this.ordenes = ordenes ?? [];
        this.cargando = false;
      },
      error: () => {
        this.error = 'No se pudo cargar el historial de ordenes';
        this.cargando = false;
      },
    });
  }

  verDetalle(venta: Venta): void {
    if (this.ordenAbierta?.id === venta.id) {
      this.ordenAbierta = null;
      this.detalle = [];
      return;
    }

    this.ordenAbierta = venta;
    this.errorDetalle = '';
    this.cargandoDetalle = true;
    this.detalle = [];
    this.ventaService.detalleOrden(venta.id).subscribe({
      next: detalle => {
        if (this.ordenAbierta !== venta) return;
        this.detalle = detalle;
        this.cargandoDetalle = false;
      },
      error: () => {
        if (this.ordenAbierta !== venta) return;
        this.errorDetalle = 'No se pudo cargar el detalle del pedido.';
        this.cargandoDetalle = false;
      },
    });
  }
}
