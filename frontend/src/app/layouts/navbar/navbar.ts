import { Component, DestroyRef, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { NavigationEnd, Router, RouterLink, RouterLinkActive } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { filter } from 'rxjs';
import { Token } from '../../service/auth/token';

@Component({
  selector: 'app-navbar',
  imports: [CommonModule, RouterLink, RouterLinkActive],
  templateUrl: './navbar.html',
  styleUrl: './navbar.css',
})
export class Navbar {
  enlacesEmpleado = [
    { ruta:'/preparacion',texto:'Preparación' },
    { ruta: '/ventas', texto: 'Ventas' },
    { ruta: '/caja', texto: 'Caja' },
    { ruta: '/menu', texto: 'Menú' },
    { ruta: '/ordenes', texto: 'Órdenes' },
    { ruta: '/cuenta', texto: 'Mi cuenta' },
  ];

  enlacesAdmin = [
    { ruta:'/preparacion',texto:'Preparación' },
    { ruta: '/dashboard', texto: 'Dashboard' },
    { ruta: '/admin/inventario', texto: 'Inventario' },
    { ruta: '/admin/proveedores', texto: 'Proveedores' },
    { ruta: '/admin/usuarios', texto: 'Usuarios' },
    { ruta: '/admin/reportes', texto: 'Reportes' },
    { ruta: '/admin/kardex', texto: 'Kardex' },
    { ruta: '/admin/caja', texto: 'Historial de caja' },
    { ruta: '/ventas', texto: 'Ventas' },
    { ruta: '/caja', texto: 'Caja' },
    { ruta: '/admin/ordenes', texto: 'Órdenes' },
    { ruta: '/cuenta', texto: 'Mi cuenta' },
  ];

  menuAbierto = false;

  constructor(private token: Token, router: Router) {
    router.events.pipe(
      filter(evento => evento instanceof NavigationEnd),
      takeUntilDestroyed(inject(DestroyRef)),
    ).subscribe(() => {
      this.menuAbierto = false;
    });
  }

  get esAdmin(): boolean {
    return this.token.getRol() === 'ADMIN';
  }

  get enlaces(): { ruta: string; texto: string }[] {
    return this.esAdmin ? this.enlacesAdmin : this.enlacesEmpleado;
  }

  alternarMenu(): void {
    this.menuAbierto = !this.menuAbierto;
  }

  cerrarConEscape(botonMenu: HTMLButtonElement): void {
    if (!this.menuAbierto) return;
    this.menuAbierto = false;
    botonMenu.focus();
  }
}
