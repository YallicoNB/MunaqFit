import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, switchMap } from 'rxjs';
import { API_URL } from '../core/api';
import { Producto, ProductoRequest, Receta } from '../models/producto';

@Injectable({
  providedIn: 'root',
})
export class ProductoService {
  private apiUrl = `${API_URL}/productos`;

  constructor(private http: HttpClient) {}

  listar(): Observable<Producto[]> {
    return this.http.get<Producto[]>(this.apiUrl);
  }

  obtener(id: number): Observable<Producto> {
    return this.http.get<Producto>(`${this.apiUrl}/${id}`);
  }

  crear(datos: ProductoRequest): Observable<Producto> {
    return this.http.post<Producto>(this.apiUrl, datos);
  }

  actualizarDatos(
    id: number, datos: Omit<ProductoRequest, 'stockActual' | 'ultimaReposicion' | 'fechaCaducidad' | 'unidadMedida'>,
  ): Observable<Producto> {
    // El PUT actual reemplaza estos campos. Leerlos al guardar, nunca desde el formulario.
    return this.obtener(id).pipe(switchMap(({ stockActual, ultimaReposicion, fechaCaducidad, unidadMedida }) =>
      this.http.put<Producto>(`${this.apiUrl}/${id}`, { ...datos, stockActual, ultimaReposicion, fechaCaducidad, unidadMedida }),
    ));
  }

  eliminar(id: number): Observable<void> {
    return this.http.delete<void>(`${this.apiUrl}/${id}`);
  }

  porCategoria(categoriaId: number): Observable<Producto[]> {
    return this.http.get<Producto[]>(`${this.apiUrl}/categoria/${categoriaId}`);
  }

  buscar(nombre: string): Observable<Producto[]> {
    const params = new HttpParams().set('nombre', nombre);
    return this.http.get<Producto[]>(`${this.apiUrl}/buscar`, { params });
  }

  /** Los insumos que usa una bebida, para ver la preparacion. */
  recetaDe(bebidaId: number): Observable<Receta[]> {
    return this.http.get<Receta[]>(`${API_URL}/empleado/menu/receta/${bebidaId}`);
  }
}
