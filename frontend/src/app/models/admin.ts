import type { UnidadMedida } from './producto';
import type { Venta } from './venta';

export interface PageResponse<T> {
  contenido: T[];
  pagina: number;
  tamano: number;
  totalElementos: number;
  totalPaginas: number;
}

export type Rol = 'ADMIN' | 'EMPLEADO';

export interface Usuario {
  id: number;
  dni: string;
  nombreCompleto: string;
  email: string;
  rol: Rol;
  estado: 'ACTIVO' | 'INACTIVO';
  ultimoLogin: string | null;
  fechaCreacion: string;
}

/** Cuerpo que espera POST /api/admin/usuarios (siempre crea como EMPLEADO). */
export interface CrearUsuarioRequest {
  dni: string;
  nombreCompleto: string;
  email: string;
  password: string;
}

export interface ActualizarUsuarioRequest extends Omit<CrearUsuarioRequest, 'password'> {
  password?: string;
}

export interface FiltrosVentas {
  pagina?: number;
  tamano?: number;
  fecha?: string;
  empleadoId?: number | null;
  estado?: Venta['estado'] | '';
}

/** Cuerpo que espera PUT /api/admin/usuarios/{id}/rol */
export interface CambiarRolRequest {
  rol: Rol;
}

export interface ProductoInventario {
  id: number;
  nombre: string;
  categoria?: string | null;
  categoriaId?: number | null;
  stockActual: number;
  stockMinimo: number;
  stockCritico: number;
  unidadMedida: UnidadMedida;
  costoUnitario: number;
  fechaCaducidad: string | null;
  ultimaReposicion?: string | null;
  estadoStock?: 'CRITICO' | 'BAJO' | 'OK';
  proveedores?: {
    id: number;
    nombre: string;
    precioUnitario: number | null;
    principal: boolean;
  }[];
}

export interface ReabastecerRequest {
  productoId: number;
  cantidad: number;
  motivo?: string;
  comprobante?: string;
  proveedorId?: number;
  fechaCaducidad?: string;
}

export interface Proveedor {
  id: number;
  nombre: string;
  ruc: string | null;
  telefono: string | null;
  direccion: string | null;
  contactoNombre: string | null;
  estado: 'ACTIVO' | 'INACTIVO';
  tipoContrato: 'FIJO' | 'VARIABLE' | null;
}

export interface DashboardMetrics {
  ventasHoy: number;
  totalClientes: number;
  productosActivos: number;
  alertasStockCritico: number;
}

export interface ReporteVentas {
  totalIngresos: number;
  totalTransacciones: number;
  promedioDiario: number;
  productoMasVendido: string;
  ingresosPorMetodoPago: Record<string, number>;
}

export interface RankingBebida {
  posicion: number;
  bebidaId: number;
  nombreBebida: string;
  cantidadVendida: number;
  totalRecaudado: number;
  porcentajeTotal: number;
}
