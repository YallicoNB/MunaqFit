import { TestBed } from '@angular/core/testing';
import { provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { AuthInterceptor } from '../interceptors/auth.interceptor';
import { API_URL } from '../core/api';
import { SesionCliente, TiendaService } from './tienda.service';

describe('Sesión de cliente independiente de caja', () => {
  let service:TiendaService;
  let http:HttpTestingController;
  const sesion:SesionCliente={token:'cliente-viejo',refreshToken:'refresh-cliente',rol:'CLIENTE',cliente:{id:1,nombre:'QA',celular:'999888777',email:'qa@example.com',fechaNacimiento:null}};
  beforeEach(()=>{
    localStorage.clear();
    localStorage.setItem('token','empleado');
    localStorage.setItem('mf-cliente-sesion',JSON.stringify(sesion));
    TestBed.configureTestingModule({providers:[provideRouter([]),provideHttpClient(withInterceptors([AuthInterceptor])),provideHttpClientTesting()]});
    service=TestBed.inject(TiendaService);http=TestBed.inject(HttpTestingController);
  });
  afterEach(()=>{http.verify();localStorage.clear();});
  it('comparte una sola rotación entre consultas concurrentes sin usar el token del empleado',()=>{
    service.pedidos().subscribe(); service.pedidos().subscribe();
    const originales=http.match(`${API_URL}/cliente/pedidos`);
    expect(originales.length).toBe(2);
    originales.forEach(r=>{
      expect(r.request.headers.get('Authorization')).toBe('Bearer cliente-viejo');
      r.flush({}, {status:401,statusText:'Unauthorized'});
    });
    const refresh=http.expectOne(`${API_URL}/auth/cliente/refresh`);
    expect(refresh.request.body).toEqual({refreshToken:'refresh-cliente'});
    expect(refresh.request.headers.has('Authorization')).toBeFalse();
    refresh.flush({...sesion,token:'cliente-nuevo',refreshToken:'refresh-nuevo'});
    const reintentos=http.match(`${API_URL}/cliente/pedidos`);
    expect(reintentos.length).toBe(2);
    reintentos.forEach(r=>{expect(r.request.headers.get('Authorization')).toBe('Bearer cliente-nuevo');r.flush([]);});
    expect(localStorage.getItem('token')).toBe('empleado');
  });
  it('cerrar sesión de cliente revoca su sesión y conserva la de caja',()=>{
    service.salir().subscribe();
    const req=http.expectOne(`${API_URL}/auth/logout`);
    expect(req.request.headers.get('Authorization')).toBe('Bearer cliente-viejo');
    req.flush({});
    expect(service.sesion).toBeNull();expect(localStorage.getItem('token')).toBe('empleado');
  });
});
