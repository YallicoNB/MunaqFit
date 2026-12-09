import { Routes } from '@angular/router';
import { authGuard, guestGuard } from './guard/auth-guard';
import { adminGuard, empleadoGuard } from './guard/role.guard';

export const routes: Routes = [
  { path:'tienda',loadComponent:()=>import('./pages/tienda/tienda').then(m=>m.Tienda) },
  { path:'tienda/cuenta',loadComponent:()=>import('./pages/tienda-cuenta/tienda-cuenta').then(m=>m.TiendaCuenta) },
  { path:'preparacion',canActivate:[empleadoGuard],loadComponent:()=>import('./pages/preparacion/preparacion').then(m=>m.Preparacion) },
  { path: 'pagar/:token', loadComponent: () => import('./pages/pago-publico/pago-publico').then(m => m.PagoPublico) },
  { path: '', canActivate: [guestGuard], loadComponent: () => import('./pages/auth/login/login').then(m => m.Login) },
  { path: 'home', canActivate: [authGuard], loadComponent: () => import('./pages/home/home').then(m => m.Home) },
  { path: 'cuenta', canActivate: [authGuard], loadComponent: () => import('./pages/cuenta/cuenta').then(m => m.Cuenta) },
  { path: 'ventas', canActivate: [empleadoGuard], loadComponent: () => import('./pages/ventas/ventas').then(m => m.Ventas) },
  { path: 'caja', canActivate: [empleadoGuard], loadComponent: () => import('./pages/caja/caja').then(m => m.Caja) },
  { path: 'admin/caja', canActivate: [adminGuard], loadComponent: () => import('./pages/caja/caja-admin').then(m => m.CajaAdmin) },
  // Modulo empleado
  { path: 'menu', canActivate: [empleadoGuard], loadComponent: () => import('./pages/menu/menu').then(m => m.Menu) },
  { path: 'ordenes', canActivate: [empleadoGuard], loadComponent: () => import('./pages/ordenes/ordenes').then(m => m.Ordenes) },
  { path: 'admin/ordenes', canActivate: [adminGuard], loadComponent: () => import('./pages/admin/ordenes/ordenes').then(m => m.OrdenesAdmin) },
  // Modulo admin
  { path: 'dashboard', canActivate: [adminGuard], loadComponent: () => import('./pages/dashboard/dashboard').then(m => m.Dashboard) },
  { path: 'admin/inventario', canActivate: [adminGuard], loadComponent: () => import('./pages/admin/inventario/inventario').then(m => m.Inventario) },
  { path: 'admin/usuarios', canActivate: [adminGuard], loadComponent: () => import('./pages/admin/usuarios/usuarios').then(m => m.Usuarios) },
  { path: 'admin/reportes', canActivate: [adminGuard], loadComponent: () => import('./pages/admin/reportes/reportes').then(m => m.Reportes) },
  { path: 'admin/kardex', canActivate: [adminGuard], loadComponent: () => import('./pages/admin/kardex/kardex').then(m => m.KardexComponent) },
  { path: 'forgot-password', loadComponent: () => import('./pages/auth/forgot-password/forgot-password').then(m => m.ForgotPassword) },
  { path: 'reset-password', loadComponent: () => import('./pages/auth/reset-password/reset-password').then(m => m.ResetPassword) },
  { path: 'admin/proveedores', canActivate: [adminGuard], loadComponent: () => import('./pages/admin/proveedores/proveedores').then(m => m.Proveedores) },
  { path: '**', redirectTo: '/home' },
];
