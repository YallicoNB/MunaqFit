import { Injectable } from '@angular/core';
import { HttpClient, HttpErrorResponse, HttpHeaders } from '@angular/common/http';
import { Observable, catchError, finalize, shareReplay, switchMap, tap, throwError } from 'rxjs';
import { API_URL } from '../core/api';
import { SesionSandbox } from './mercadopago.service';

export interface BebidaPublica { id: number; nombre: string; descripcion: string; precio: number; imagenUrl: string; categoria: string; disponible: boolean; cantidadDisponible: number; }
export interface ConfiguracionTienda { preparacionMinutos: number; igvTasa: number; zonaHoraria: string; sandbox: boolean; }
export interface PedidoWeb { solicitudId: string; nombre: string; celular: string; email?: string; notas?: string; detalles: { bebidaId: number; cantidad: number }[]; }
export interface PerfilCliente { id: number; nombre: string; celular: string; email: string; fechaNacimiento: string | null; }
export interface SesionCliente { token: string; refreshToken: string; rol: 'CLIENTE'; cliente: PerfilCliente; }

@Injectable({ providedIn: 'root' })
export class TiendaService {
  private readonly clave = 'mf-cliente-sesion';
  private refresco: Observable<SesionCliente> | null = null;
  constructor(private http: HttpClient) {}
  get sesion(): SesionCliente | null {
    try { return JSON.parse(localStorage.getItem(this.clave) ?? 'null') as SesionCliente | null; }
    catch { localStorage.removeItem(this.clave); return null; }
  }
  catalogo(): Observable<BebidaPublica[]> { return this.http.get<BebidaPublica[]>(`${API_URL}/public/tienda/catalogo`); }
  configuracion(): Observable<ConfiguracionTienda> { return this.http.get<ConfiguracionTienda>(`${API_URL}/public/tienda/configuracion`); }
  crear(pedido: PedidoWeb): Observable<SesionSandbox> {
    return this.sesion ? this.privado<SesionSandbox>('POST', '/cliente/pedidos', pedido)
      : this.http.post<SesionSandbox>(`${API_URL}/public/tienda/pedidos`, pedido);
  }
  pedidos(): Observable<SesionSandbox[]> { return this.privado<SesionSandbox[]>('GET', '/cliente/pedidos'); }
  entrar(email: string, password: string): Observable<SesionCliente> {
    return this.http.post<SesionCliente>(`${API_URL}/auth/cliente/login`, { email, password }).pipe(tap(s => this.guardar(s)));
  }
  registrar(datos: { nombre: string; celular: string; email: string; password: string; fechaNacimiento?: string }): Observable<SesionCliente> {
    return this.http.post<SesionCliente>(`${API_URL}/auth/cliente/registro`, datos).pipe(tap(s => this.guardar(s)));
  }
  salir(): Observable<unknown> {
    const s = this.sesion;
    return this.http.post(`${API_URL}/auth/logout`, { refreshToken: s?.refreshToken }, {
      headers: new HttpHeaders(s ? { Authorization: `Bearer ${s.token}` } : {}),
    }).pipe(tap(() => localStorage.removeItem(this.clave)));
  }
  private guardar(s: SesionCliente): void { localStorage.setItem(this.clave, JSON.stringify(s)); }
  private privado<T>(method: 'GET' | 'POST', ruta: string, body?: unknown): Observable<T> {
    const enviar = (token?: string) => this.http.request<T>(method, `${API_URL}${ruta}`, {
      body, headers: new HttpHeaders(token ? { Authorization: `Bearer ${token}` } : {}),
    });
    return enviar(this.sesion?.token).pipe(catchError((e: HttpErrorResponse) => {
      const s = this.sesion;
      if (e.status !== 401 || !s) return throwError(() => e);
      if (!this.refresco) this.refresco = this.http.post<SesionCliente>(`${API_URL}/auth/cliente/refresh`, { refreshToken: s.refreshToken })
        .pipe(tap(n => this.guardar(n)), finalize(() => this.refresco = null), shareReplay({ bufferSize: 1, refCount: false }));
      return this.refresco.pipe(
        catchError(error => { localStorage.removeItem(this.clave); return throwError(() => error); }),
        switchMap(n => enviar(n.token)),
      );
    }));
  }
}
