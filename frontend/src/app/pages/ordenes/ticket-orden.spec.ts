import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { API_URL } from '../../core/api';
import { TicketOrden } from './ticket-orden';

describe('Ticket de una orden', () => {
  it('consulta HTML mediante HttpClient y comunica el error autorizado del servidor', () => {
    TestBed.configureTestingModule({
      imports: [TicketOrden], providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    const http = TestBed.inject(HttpTestingController);
    const fixture = TestBed.createComponent(TicketOrden);
    fixture.componentRef.setInput('ventaId', 42);
    fixture.componentInstance.mostrar();
    const solicitud = http.expectOne(`${API_URL}/empleado/ventas/42/ticket/imprimir`);
    expect(solicitud.request.method).toBe('GET');
    expect(solicitud.request.responseType).toBe('text');
    solicitud.flush('Venta ajena', { status: 403, statusText: 'Forbidden' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Venta ajena');
    expect(fixture.nativeElement.querySelector('iframe')).toBeNull();
    http.verify();
  });
});
