import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { API_URL } from '../core/api';
import { PageResponse } from '../models/admin';

export interface TurnoCaja {
  id: number;
  usuarioId: number;
  estado: 'ABIERTO' | 'CERRADO';
  abiertoEn: string;
  cerradoEn: string | null;
  efectivoInicial: number;
  ventasEfectivo: number;
  efectivoEsperado: number;
  efectivoContado: number | null;
  diferencia: number | null;
}

export interface AperturaCaja {
  solicitudId: string;
  efectivoInicial: number;
}

export interface CierreCaja {
  solicitudId: string;
  efectivoContado: number;
  observacion?: string;
}

export interface FiltrosCaja {
  desde: string;
  hasta: string;
  usuarioId: number | null;
}

@Injectable({ providedIn: 'root' })
export class CajaService {
  private readonly urlTurnos = `${API_URL}/empleado/caja/turnos`;

  constructor(private http: HttpClient) {}

  actual(): Observable<TurnoCaja | null> {
    return this.http.get<TurnoCaja | null>(`${this.urlTurnos}/actual`);
  }

  abrir(datos: AperturaCaja): Observable<TurnoCaja> {
    return this.http.post<TurnoCaja>(this.urlTurnos, datos);
  }

  cerrar(id: number, datos: CierreCaja): Observable<TurnoCaja> {
    return this.http.post<TurnoCaja>(`${this.urlTurnos}/${id}/cerrar`, datos);
  }

  historial(pagina: number, filtros: FiltrosCaja): Observable<PageResponse<TurnoCaja>> {
    let params = new HttpParams().set('pagina', pagina).set('tamano', 20);
    if (filtros.desde) params = params.set('desde', filtros.desde);
    if (filtros.hasta) params = params.set('hasta', filtros.hasta);
    if (filtros.usuarioId != null) params = params.set('usuarioId', filtros.usuarioId);
    return this.http.get<PageResponse<TurnoCaja>>(`${API_URL}/admin/caja/turnos`, { params });
  }
}
