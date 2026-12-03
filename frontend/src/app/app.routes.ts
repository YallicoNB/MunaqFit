import { Routes } from '@angular/router';
import { Login } from './pages/auth/login/login';
import { Home } from './pages/home/home';
import { Cuenta } from './pages/cuenta/cuenta';
import { Ventas } from './pages/ventas/ventas';
import { authGuard, guestGuard } from './guard/auth-guard';
import { adminGuard, empleadoGuard } from './guard/role.guard';
import { Menu } from './pages/menu/menu';
import { Ordenes } from './pages/ordenes/ordenes';
import { Dashboard } from './pages/dashboard/dashboard';
import { Inventario } from './pages/admin/inventario/inventario';
import { Usuarios } from './pages/admin/usuarios/usuarios';
import { Reportes } from './pages/admin/reportes/reportes';
import { KardexComponent } from './pages/admin/kardex/kardex';
import { ForgotPassword } from './pages/auth/forgot-password/forgot-password';
import { ResetPassword } from './pages/auth/reset-password/reset-password';
import { OrdenesAdmin } from './pages/admin/ordenes/ordenes';
import { Proveedores } from './pages/admin/proveedores/proveedores';

export const routes: Routes = [
  { path:'tienda',loadComponent:()=>import('./pages/tienda/tienda').then(m=>m.Tienda) },
  { path:'tienda/cuenta',loadComponent:()=>import('./pages/tienda-cuenta/tienda-cuenta').then(m=>m.TiendaCuenta) },
  { path:'preparacion',canActivate:[empleadoGuard],loadComponent:()=>import('./pages/preparacion/preparacion').then(m=>m.Preparacion) },
  { path: 'pagar/:token', loadComponent: () => import('./pages/pago-publico/pago-publico').then(m => m.PagoPublico) },
  { path: '', component: Login, canActivate: [guestGuard] },
  { path: 'home', component: Home, canActivate: [authGuard] },
  { path: 'cuenta', component: Cuenta, canActivate: [authGuard] },
  { path: 'ventas', component: Ventas, canActivate: [empleadoGuard] },
  // Modulo empleado
  { path: 'menu', component: Menu, canActivate: [empleadoGuard] },
  { path: 'ordenes', component: Ordenes, canActivate: [empleadoGuard] },
  { path: 'admin/ordenes', component: OrdenesAdmin, canActivate: [adminGuard] },
  // Modulo admin
  { path: 'dashboard', component: Dashboard, canActivate: [adminGuard] },
  { path: 'admin/inventario', component: Inventario, canActivate: [adminGuard] },
  { path: 'admin/usuarios', component: Usuarios, canActivate: [adminGuard] },
  { path: 'admin/reportes', component: Reportes, canActivate: [adminGuard] },
  { path: 'admin/kardex', component: KardexComponent, canActivate: [adminGuard] },
  { path: 'forgot-password', component: ForgotPassword },
  { path: 'reset-password', component: ResetPassword },
  { path: 'admin/proveedores', component: Proveedores, canActivate: [adminGuard] },
  { path: '**', redirectTo: '/home' },
];
