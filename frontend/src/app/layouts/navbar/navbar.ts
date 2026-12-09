import { Component, DestroyRef, EventEmitter, Output, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { NavigationEnd, Router, RouterLink, RouterLinkActive } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { filter } from 'rxjs';
import { NavbarCuenta } from '../navbar-cuenta/navbar-cuenta';
import { Token } from '../../service/auth/token';

@Component({
  selector: 'app-navbar',
  imports: [CommonModule, RouterLink, RouterLinkActive, NavbarCuenta],
  templateUrl: './navbar.html',
  styleUrl: './navbar.css',
})
export class Navbar {
  @Output() cuentaAbiertaChange = new EventEmitter<boolean>();

  enlacesEmpleado = [
    { ruta:'/preparacion',texto:'Preparación' },
    { ruta: '/ventas', texto: 'Ventas' },
    { ruta: '/caja', texto: 'Caja' },
    { ruta: '/menu', texto: 'Menú' },
    { ruta: '/ordenes', texto: 'Órdenes' },
    { ruta: '/cuenta', texto: 'Cuenta' }
  ];

  enlacesAdmin = [
    { ruta:'/preparacion',texto:'Preparación' },
    { ruta: '/dashboard', texto: 'Dashboard' },
    { ruta: '/admin/inventario', texto: 'Inventario' },
    { ruta: '/admin/usuarios', texto: 'Usuarios' },
    { ruta: '/admin/reportes', texto: 'Reportes' },
    { ruta: '/admin/kardex', texto: 'Kardex' },
    { ruta: '/admin/caja', texto: 'Historial de caja' },
    { ruta: '/ventas', texto: 'Ventas' },
    { ruta: '/caja', texto: 'Caja' },
    { ruta: '/admin/ordenes', texto: 'Órdenes' }
  ];

  cuentaAbierta = false;
  menuAbierto = false;

  constructor(private token: Token, router: Router) {
    router.events.pipe(
      filter(evento => evento instanceof NavigationEnd),
      takeUntilDestroyed(inject(DestroyRef)),
    ).subscribe(() => {
      this.menuAbierto = false;
      if (this.cuentaAbierta) this.cerrarCuenta();
    });
  }

  get esAdmin(): boolean {
    return this.token.getRol() === 'ADMIN';
  }

  get nombreUsuario(): string {
    return this.token.getNombre() || 'Usuario';
  }

  get enlaces(): { ruta: string; texto: string }[] {
    return this.esAdmin ? this.enlacesAdmin : this.enlacesEmpleado;
  }

  alternarCuenta(): void {
    this.menuAbierto = false;
    this.cuentaAbierta = !this.cuentaAbierta;
    this.cuentaAbiertaChange.emit(this.cuentaAbierta);
  }

  cerrarCuenta(): void {
    this.cuentaAbierta = false;
    this.cuentaAbiertaChange.emit(false);
  }

  alternarMenu(): void {
    if (this.cuentaAbierta) this.cerrarCuenta();
    this.menuAbierto = !this.menuAbierto;
  }

  cerrarConEscape(botonMenu: HTMLButtonElement, botonCuenta: HTMLButtonElement): void {
    if (this.cuentaAbierta) {
      this.cerrarCuenta();
      botonCuenta.focus();
    } else if (this.menuAbierto) {
      this.menuAbierto = false;
      botonMenu.focus();
    }
  }
}
