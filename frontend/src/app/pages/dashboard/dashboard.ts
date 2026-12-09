import { Component, OnInit } from '@angular/core';
import { CommonModule, DecimalPipe } from '@angular/common';
import { ReporteService } from '../../service/reporte.service';
import { catchError, forkJoin, of } from 'rxjs';
import { DashboardMetrics, RankingBebida, ReporteVentas } from '../../models/admin';

@Component({
  selector: 'app-dashboard',
  imports: [CommonModule, DecimalPipe],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.css',
})
export class Dashboard implements OnInit {
  metricas: DashboardMetrics | null = null;
  reporte: ReporteVentas | null = null;
  ranking: RankingBebida[] = [];
  valorInventario = 0;
  cargando = true;
  error = '';

  constructor(private reporteService: ReporteService) {}

  ngOnInit(): void {
    this.cargar();
  }

  cargar(): void {
    this.cargando = true;
    this.error = '';

    forkJoin({
      metricas: this.reporteService.metricas().pipe(catchError(() => of(null))),
      reporte: this.reporteService.ventasUltimoMes().pipe(catchError(() => of(null))),
      ranking: this.reporteService.rankingUltimoMes().pipe(catchError(() => of(null))),
      valor: this.reporteService.valorizacion().pipe(catchError(() => of(null))),
    }).subscribe(({ metricas, reporte, ranking, valor }) => {
      this.metricas = metricas;
      this.reporte = reporte;
      this.ranking = ranking ?? [];
      this.valorInventario = valor ?? 0;
      this.error = [metricas, reporte, ranking, valor].includes(null) ? 'No se pudieron cargar todos los datos del dashboard.' : '';
      this.cargando = false;
    });
  }

  get clavesPago(): string[] {
    return this.reporte ? Object.keys(this.reporte.ingresosPorMetodoPago ?? {}) : [];
  }
}
