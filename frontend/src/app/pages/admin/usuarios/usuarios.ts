import { Component, inject, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule, FormBuilder, Validators } from '@angular/forms';
import { AdminService } from '../../../service/admin.service';
import { Rol, Usuario, PageResponse } from '../../../models/admin';
import { Token } from '../../../service/auth/token';
import { Boton } from '../../../shared/boton/boton';
import { Modal } from '../../../shared/modal/modal';
import { CampoInput } from '../../../shared/input/input';
import { Spinner } from '../../../shared/spinner/spinner';
import { EstadoVacio } from '../../../shared/estado-vacio/estado-vacio';
import { FechaLimaPipe } from '../../../shared/fecha-lima.pipe';
import { mensajeApi } from '../../../core/error-api';

@Component({
  selector: 'app-usuarios',
  imports: [CommonModule, FormsModule, ReactiveFormsModule, Boton, Modal, CampoInput, Spinner, EstadoVacio, FechaLimaPipe],
  templateUrl: './usuarios.html',
  styleUrl: './usuarios.css',
})
export class Usuarios implements OnInit {
  pagina: PageResponse<Usuario> | null = null;
  cargando = true;
  error = '';
  mensaje = '';

  //Filtros
  terminoBusqueda = '';
  estadoFiltro = '';
  paginaActual = 0;
  tamano = 20;

  //El backend siempre crea al usuario con rol EMPLEADO.
  mostrarFormulario = false;
  guardando = false;
  usuarioEditado: Usuario | null = null;
  errorFormulario = '';
  readonly formularioUsuario = inject(FormBuilder).nonNullable.group({
    dni: ['', [Validators.required, Validators.pattern(/^\d{8}$/)]],
    nombreCompleto: ['', [Validators.required, Validators.pattern(/^\s*\S(?:.*\S)?\s*$/), Validators.minLength(3), Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(100)]],
    password: ['', [Validators.minLength(8), Validators.maxLength(72)]],
  });

  constructor(
    private adminService: AdminService,
    private token: Token
  ) {}

  get usuarios(): Usuario[] {
    return this.pagina?.contenido ?? [];
  }

  get totalPaginas(): number {
    return this.pagina?.totalPaginas ?? 0;
  }

  ngOnInit(): void {
    this.cargar();
  }

  cargar(): void {
    this.cargando = true;
    this.error = '';
    this.adminService
      .listarUsuarios(this.paginaActual, this.tamano, this.terminoBusqueda, this.estadoFiltro)
      .subscribe({
        next: (p) => {
          this.pagina = p;
          this.cargando = false;
        },
        error: () => {
          this.error = 'No se pudieron cargar los usuarios';
          this.cargando = false;
        },
      });
  }

  aplicarFiltros(): void {
    this.paginaActual = 0;
    this.cargar();
  }

  irPagina(p: number): void {
    if (p < 0 || p >= this.totalPaginas) return;
    this.paginaActual = p;
    this.cargar();
  }

  abrirFormulario(usuario: Usuario | null = null): void {
    this.usuarioEditado = usuario;
    const password = this.formularioUsuario.controls.password;
    if (usuario) password.removeValidators(Validators.required);
    else password.addValidators(Validators.required);
    this.formularioUsuario.reset({
      dni: usuario?.dni ?? '', nombreCompleto: usuario?.nombreCompleto ?? '',
      email: usuario?.email ?? '', password: '',
    });
    this.mostrarFormulario = true;
    this.errorFormulario = '';
    this.mensaje = '';
  }

  cerrarFormulario(): void {
    if (!this.guardando) this.mostrarFormulario = false;
  }

  guardar(): void {
    if (this.guardando) return;
    const nombre = this.formularioUsuario.controls.nombreCompleto;
    nombre.setValue(nombre.value.trim());
    if (this.formularioUsuario.invalid) {
      this.formularioUsuario.markAllAsTouched();
      return;
    }

    this.guardando = true;
    this.errorFormulario = '';
    const editado = this.usuarioEditado;
    const { password, ...datos } = this.formularioUsuario.getRawValue();
    const guardar = editado
      ? this.adminService.actualizarUsuario(editado.id, password ? { ...datos, password } : datos)
      : this.adminService.crearUsuario({ ...datos, password });
    guardar.subscribe({
      next: (u) => {
        this.mensaje = `Usuario ${u.nombreCompleto} ${editado ? 'actualizado' : 'creado'}`;
        this.guardando = false;
        this.mostrarFormulario = false;
        this.cargar();
      },
      error: (e) => {
        this.errorFormulario = mensajeApi(e, 'No se pudo guardar el usuario.');
        this.guardando = false;
      },
    });
  }

  desactivar(usuario: Usuario): void {
    if (!confirm(`Inactivar a ${usuario.nombreCompleto}?`)) return;

    this.adminService.eliminarUsuario(usuario.id).subscribe({
      next: () => {
        this.mensaje = `Usuario ${usuario.nombreCompleto} inactivado`;
        this.cargar();
      },
      error: (e) => (this.error = mensajeApi(e, 'No se pudo inactivar el usuario')),
    });
  }

  esMiUsuario(usuario: Usuario): boolean {
    return usuario.dni === this.token.getDni();
  }

  cambiarRol(usuario: Usuario, nuevoRol: Rol): void {
    if (usuario.rol === nuevoRol) return;

    this.error = '';
    this.mensaje = '';

    this.adminService.cambiarRol(usuario.id, nuevoRol).subscribe({
      next: (u) => {
        usuario.rol = u.rol;
        this.mensaje = `Rol de ${u.nombreCompleto} actualizado a ${u.rol}`;
      },
      error: (e) => {
        this.error = mensajeApi(e, 'No se pudo cambiar el rol');
      },
    });
  }
}
