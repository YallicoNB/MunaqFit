import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { API_URL } from '../core/api';

export interface IntentoSandbox {
  intentoId: string;
  estado: 'PROCESANDO' | 'PENDIENTE' | 'APROBADO' | 'RECHAZADO' | 'ERROR';
  mensaje: string;
  proveedorId: string | null;
}
export interface SesionSandbox {
  sesionId: number;
  ventaId: number;
  numeroPedido: string;
  estadoVenta: 'PENDIENTE' | 'PAGADO' | 'CANCELADO';
  total: number;
  descuento?: number;
  beneficioCodigo?: string | null;
  expiraEn: string;
  expirada: boolean;
  urlPago: string;
  publicKey: string;
  sandbox: boolean;
  items: { nombre: string; cantidad: number; subtotal: number }[];
  intento: IntentoSandbox | null;
  tipoVenta?: 'LOCAL'|'RECOJO'|'DELIVERY';
  origen?: 'CAJA'|'WEB';
  estadoPreparacion?: 'NO_INICIADO'|'POR_PREPARAR'|'EN_PREPARACION'|'LISTO'|'ENTREGADO';
  preparacionMinutos?: number;
  listoEstimadoEn?: string|null;
}
export interface PedidoSandbox {
  solicitudId: string;
  mesa?: number;
  tipoVenta: 'LOCAL' | 'RECOJO';
  notas?: string;
  detalles: { bebidaId: number; cantidad: number }[];
}
export interface PagoSandbox {
  intentoId: string;
  metodo: 'YAPE' | 'TARJETA';
  token: string;
  email: string;
  celular?: string;
  paymentMethodId?: string;
  paymentTypeId?: string;
  documentoTipo?: string;
  documentoNumero?: string;
  cuotas?: number;
}
export interface CardFormData {
  token: string;
  payment_method_id: string;
  installments: number;
  payer: { email: string; identification?: { type: string; number: string } };
}
export interface CardAdditionalData { paymentTypeId: string; }
interface Brick { unmount(): Promise<void>; }
interface MercadoPagoSDK {
  yape(datos: { otp: string; phoneNumber: string }): { create(): Promise<{ id: string }> };
  bricks(): { create(tipo: string, id: string, opciones: unknown): Promise<Brick> };
}
declare global {
  interface Window { MercadoPago?: new (key: string, options: { locale: string }) => MercadoPagoSDK; }
}

@Injectable({ providedIn: 'root' })
export class MercadoPagoService {
  private sdk: Promise<void> | null = null;
  constructor(private http: HttpClient) {}
  configuracion(): Observable<{ configurado: boolean; sandbox: boolean }> {
    return this.http.get<{ configurado: boolean; sandbox: boolean }>(`${API_URL}/mercadopago/configuracion`);
  }
  crear(pedido: PedidoSandbox): Observable<SesionSandbox> {
    return this.http.post<SesionSandbox>(`${API_URL}/mercadopago/sesiones`, pedido);
  }
  caja(id: number): Observable<SesionSandbox> {
    return this.http.get<SesionSandbox>(`${API_URL}/mercadopago/sesiones/${id}`);
  }
  renovar(id: number): Observable<SesionSandbox> {
    return this.http.post<SesionSandbox>(`${API_URL}/mercadopago/sesiones/${id}/renovar`, {});
  }
  cancelar(id: number): Observable<SesionSandbox> {
    return this.http.post<SesionSandbox>(`${API_URL}/mercadopago/sesiones/${id}/cancelar`, {});
  }
  consultar(token: string): Observable<SesionSandbox> {
    return this.http.get<SesionSandbox>(`${API_URL}/public/pagos/${token}`);
  }
  sincronizar(token: string): Observable<SesionSandbox> {
    return this.http.post<SesionSandbox>(`${API_URL}/public/pagos/${token}/sincronizar`, {});
  }
  pagar(token: string, pago: PagoSandbox): Observable<SesionSandbox> {
    return this.http.post<SesionSandbox>(`${API_URL}/public/pagos/${token}/pagar`, pago);
  }
  async cliente(key: string): Promise<MercadoPagoSDK> {
    if (!window.MercadoPago) {
      if (!this.sdk) {
        this.sdk = new Promise<void>((resolve, reject) => {
          const script = document.createElement('script');
          script.src = 'https://sdk.mercadopago.com/js/v2'; script.async = true;
          script.onload = () => window.MercadoPago ? resolve() : reject(new Error('SDK no disponible'));
          script.onerror = () => reject(new Error('No se pudo cargar Mercado Pago. Revisa tu conexion.'));
          document.head.appendChild(script);
        }).catch(error => { this.sdk = null; throw error; });
      }
      await this.sdk;
    }
    if (!window.MercadoPago) throw new Error('Mercado Pago no esta disponible');
    return new window.MercadoPago(key, { locale: 'es-PE' });
  }
}
