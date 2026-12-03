import { Component, OnInit } from '@angular/core';
import { Router } from '@angular/router';
import { Token } from '../../service/auth/token';
import { AuthService } from '../../service/auth/auth.service';

@Component({
  selector: 'app-cuenta',
  imports: [],
  templateUrl: './cuenta.html',
  styleUrl: './cuenta.css',
})
export class Cuenta implements OnInit {
  dni = '';
  nombre = '';
  email = '';
  rol = '';
  rolLegible = '';

  constructor(private token: Token, private router: Router,private auth:AuthService) {}

  ngOnInit(): void {
    this.dni = this.token.getDni() ?? 'No disponible';
    this.nombre = this.token.getNombre() ?? 'No disponible';
    this.email = this.token.getEmail() ?? 'No disponible';
    this.rol = this.token.getRol() ?? 'No disponible';
    this.rolLegible = this.rol === 'ADMIN' ? 'Administrador' : 'Empleado';
  }

  cerrarSesion(): void {
    this.auth.cerrarSesion().subscribe({next:()=>{this.token.cerrarSesion();void this.router.navigate(['/']);},
      error:()=>window.alert('No se pudo cerrar la sesión en el servidor. Reintenta cuando tengas conexión.')});
  }
}
