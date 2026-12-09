import { Component, input, OnInit, output } from '@angular/core';
import { FormsModule, NgForm } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { mensajeApi } from '../../../core/error-api';
import { ProductoInventario, Proveedor } from '../../../models/admin';
import { Producto, ProductoRequest, UnidadMedida } from '../../../models/producto';
import { AdminService } from '../../../service/admin.service';
import { ProductoService } from '../../../service/producto.service';
import { Modal } from '../../../shared/modal/modal';

@Component({
  selector: 'app-insumo-editor',
  imports: [FormsModule, Modal],
  templateUrl: './insumo-editor.html',
})
export class InsumoEditor implements OnInit {
  readonly fila = input<ProductoInventario | null>(null);
  readonly cancelar = output<void>();
  readonly guardado = output<string>();
  readonly reposicion = output<ProductoInventario>();
  readonly unidades: UnidadMedida[] = ['KG', 'G', 'L', 'ML', 'UNIDAD'];

  producto: Producto | null = null;
  categorias: NonNullable<Producto['categoria']>[] = [];
  proveedores: Proveedor[] = [];
  nombre = '';
  categoriaId: number | null = null;
  unidadMedida: UnidadMedida = 'UNIDAD';
  stockMinimo: number | null = 0;
  stockCritico: number | null = 0;
  costoUnitario: number | null = 0;
  asignaciones: ProductoRequest['proveedores'] = [];
  cargando = true;
  listo = false;
  guardando = false;
  error = '';

  constructor(private productos: ProductoService, private admin: AdminService) {}

  ngOnInit(): void {
    this.cargar();
  }

  cargar(): void {
    this.cargando = true;
    this.error = '';
    forkJoin({ productos: this.productos.listar(), proveedores: this.admin.listarProveedores() }).subscribe({
      next: ({ productos, proveedores }) => {
        const fila = this.fila();
        const producto = productos.find(p => p.id === fila?.id) ?? null;
        this.cargando = false;
        if (fila && !producto) {
          this.error = 'El insumo ya no está disponible. Recarga el inventario.';
          return;
        }
        const categorias = productos.flatMap(p => p.categoria ? [p.categoria] : []);
        this.categorias = [...new Map(categorias.map(c => [c.id, c])).values()]
          .sort((a, b) => a.nombre.localeCompare(b.nombre, 'es'));
        this.proveedores = proveedores;
        this.producto = producto;
        if (producto) {
          this.nombre = producto.nombre;
          this.categoriaId = producto.categoria?.id ?? null;
          this.unidadMedida = producto.unidadMedida;
          this.stockMinimo = producto.stockMinimo;
          this.stockCritico = producto.stockCritico;
          this.costoUnitario = producto.costoUnitario;
          this.asignaciones = producto.proveedores.map(p => ({
            proveedorId: p.id, precioUnitario: p.precioUnitario, esPrincipal: p.esPrincipal,
          }));
        }
        this.listo = true;
      },
      error: error => {
        this.error = mensajeApi(error, 'No se pudieron cargar los insumos y proveedores.');
        this.cargando = false;
      },
    });
  }

  get siguienteProveedor(): Proveedor | undefined {
    return this.proveedores.find(p => p.estado === 'ACTIVO' && !this.asignaciones.some(a => a.proveedorId === p.id));
  }

  opcionesProveedor(indice: number): Proveedor[] {
    return this.proveedores.filter(p =>
      p.id === this.asignaciones[indice].proveedorId ||
      (p.estado === 'ACTIVO' && !this.asignaciones.some(a => a.proveedorId === p.id)),
    );
  }

  agregarProveedor(): void {
    const proveedor = this.siguienteProveedor;
    if (proveedor) this.asignaciones.push({
      proveedorId: proveedor.id, precioUnitario: 0, esPrincipal: !this.asignaciones.length,
    });
  }

  principal(indice: number): void {
    this.asignaciones.forEach((asignacion, posicion) => asignacion.esPrincipal = posicion === indice);
  }

  quitarProveedor(indice: number): void {
    const [saliente] = this.asignaciones.splice(indice, 1);
    if (saliente.esPrincipal && this.asignaciones.length) this.principal(0);
  }

  guardar(formulario: NgForm): void {
    if (this.guardando || !this.listo) return;
    formulario.form.markAllAsTouched();
    const nombre = this.nombre.trim();
    const { categoriaId, stockMinimo, stockCritico, costoUnitario } = this;
    if (formulario.invalid || !nombre || !categoriaId || stockMinimo === null ||
      stockCritico === null || costoUnitario === null || !this.asignaciones.length) {
      this.error = 'Completa el nombre, la categoría, los importes y al menos un proveedor.';
      return;
    }
    if (stockCritico > stockMinimo) {
      this.error = 'El stock crítico debe ser menor o igual al stock mínimo.';
      return;
    }
    const datos = { nombre, categoriaId, stockMinimo, stockCritico, costoUnitario,
      unidadMedida: this.unidadMedida, proveedores: this.asignaciones.map(p => ({ ...p })) };
    if (this.asignaciones.some(a => !this.proveedores.some(p => p.id === a.proveedorId))) {
      this.error = 'Selecciona un proveedor válido para cada asignación.';
      return;
    }
    const { unidadMedida, ...datosEditables } = datos;
    const solicitud = this.producto
      ? this.productos.actualizarDatos(this.producto.id, datosEditables)
      : this.productos.crear({ ...datosEditables, unidadMedida, stockActual: 0, ultimaReposicion: null, fechaCaducidad: null });
    this.guardando = true;
    this.error = '';
    solicitud.subscribe({
      next: producto => this.guardado.emit(`Insumo ${producto.nombre} ${this.producto ? 'actualizado' : 'creado'}.`),
      error: error => {
        this.error = mensajeApi(error, 'No se pudo guardar el insumo.');
        this.guardando = false;
      },
    });
  }

  eliminar(): void {
    const producto = this.producto;
    if (!producto || this.guardando || !confirm(`¿Eliminar el insumo ${producto.nombre}?`)) return;
    this.guardando = true;
    this.error = '';
    this.productos.eliminar(producto.id).subscribe({
      next: () => this.guardado.emit(`Insumo ${producto.nombre} eliminado.`),
      error: error => {
        this.error = mensajeApi(error, 'No se pudo eliminar el insumo. Comprueba si está asociado a recetas o movimientos.');
        this.guardando = false;
      },
    });
  }
}
