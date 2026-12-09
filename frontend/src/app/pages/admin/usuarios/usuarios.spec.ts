import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { API_URL } from '../../../core/api';
import { Usuario } from '../../../models/admin';
import { Usuarios } from './usuarios';

describe('Edición de usuarios', () => {
  const url = `${API_URL}/admin/usuarios`;
  const usuario: Usuario = {
    id: 8, dni: '00000008', nombreCompleto: 'Empleado prueba', email: 'prueba@example.com',
    estado: 'ACTIVO', rol: 'EMPLEADO', ultimoLogin: null, fechaCreacion: '2026-12-03T09:00:00',
  };

  it('omite la contraseña vacía, conserva el formulario en un 409 y espera confirmación para cerrar', () => {
    TestBed.configureTestingModule({
      imports: [Usuarios], providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    const componente = TestBed.createComponent(Usuarios).componentInstance;
    const http = TestBed.inject(HttpTestingController);
    componente.abrirFormulario(usuario);
    componente.formularioUsuario.controls.nombreCompleto.setValue('Nombre corregido');
    componente.guardar();
    const intento = http.expectOne(`${url}/8`);
    expect(intento.request.method).toBe('PUT');
    expect(intento.request.body).toEqual({
      dni: usuario.dni, email: usuario.email, nombreCompleto: 'Nombre corregido',
    });
    expect(componente.mensaje).toBe('');
    intento.flush({ message: 'El correo ya está registrado' }, { status: 409, statusText: 'Conflict' });
    expect(componente.mostrarFormulario).toBeTrue();
    expect(componente.errorFormulario).toBe('El correo ya está registrado');
    expect(componente.formularioUsuario.controls.nombreCompleto.value).toBe('Nombre corregido');

    componente.guardar();
    http.expectOne(`${url}/8`).flush({ ...usuario, nombreCompleto: 'Nombre corregido' });
    http.expectOne(req => req.url === url).flush({ contenido: [], totalPaginas: 0 });
    expect(componente.mostrarFormulario).toBeFalse();
    expect(componente.mensaje).toContain('actualizado');
    http.verify();
  });
});
