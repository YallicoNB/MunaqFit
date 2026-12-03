import { environment } from '../../environments/environment';

/**
 * URL base del backend. Se centraliza aqui para que los servicios nuevos
 * no repitan la direccion.
 *
 * En desarrollo apunta a http://localhost:8080/api.
 * En produccion (Vercel) apunta al backend desplegado en Render.
 */
declare global { interface Window { MUNAQFIT_CONFIG?: { apiUrl?:string;entorno?:string }; } }
export const API_URL = window.MUNAQFIT_CONFIG?.apiUrl || environment.apiUrl;
