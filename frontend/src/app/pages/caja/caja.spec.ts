import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { NgForm } from '@angular/forms';
import { By } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { API_URL } from '../../core/api';
import { TurnoCaja } from '../../service/caja.service';
import { Token } from '../../service/auth/token';
import { Caja } from './caja';

describe('Caja por turnos', () => {
  const url = `${API_URL}/empleado/caja/turnos`;
  const abierto: TurnoCaja = {
    id: 1, usuarioId: 2, estado: 'ABIERTO', abiertoEn: '2026-12-03T09:00:00', cerradoEn: null,
    efectivoInicial: 100, ventasEfectivo: 18.88, efectivoEsperado: 118.88,
    efectivoContado: null, diferencia: null,
  };
  let fixture: ComponentFixture<Caja>;
  let http: HttpTestingController;

  function montar(): void {
    fixture = TestBed.createComponent(Caja);
    fixture.detectChanges();
  }

  function formulario(): NgForm {
    return fixture.debugElement.query(By.directive(NgForm)).injector.get(NgForm);
  }

  beforeEach(() => {
    sessionStorage.removeItem('mf-turno-pendiente-00000002');
    TestBed.configureTestingModule({
      imports: [Caja],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting(),
        { provide: Token, useValue: { getDni: () => '00000002' } }],
    });
    http = TestBed.inject(HttpTestingController);
    montar();
  });

  afterEach(() => {
    http.verify();
    sessionStorage.removeItem('mf-turno-pendiente-00000002');
  });

  it('recupera una apertura con el mismo UUID y muestra la diferencia devuelta al cerrar', async () => {
    const componente = fixture.componentInstance;
    http.expectOne(`${url}/actual`).flush(null, { status: 204, statusText: 'No Content' });
    componente.inicial = 100;
    fixture.detectChanges();
    await fixture.whenStable();
    componente.abrir(formulario());
    const apertura = http.expectOne(url);
    expect(apertura.request.method).toBe('POST');
    expect(apertura.request.body.efectivoInicial).toBe(100);
    const solicitudId = apertura.request.body.solicitudId;
    apertura.error(new ProgressEvent('error'));

    fixture.destroy();
    montar();
    http.expectOne(`${url}/actual`).flush(abierto);
    fixture.componentInstance.reintentar();
    const reintento = http.expectOne(url);
    expect(reintento.request.body.solicitudId).toBe(solicitudId);
    reintento.flush(abierto);

    fixture.componentInstance.contado = 120;
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.componentInstance.cerrar(formulario());
    const cierre = http.expectOne(`${url}/1/cerrar`);
    expect(cierre.request.body.efectivoContado).toBe(120);
    cierre.flush({ ...abierto, estado: 'CERRADO', cerradoEn: '2026-12-03T11:30:00',
      efectivoContado: 120, diferencia: 1.12 });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('Cerrado');
    expect(fixture.nativeElement.textContent).toContain('1.12');
  });

  it('mantiene ventas accesible cuando el servidor aún no implementa caja', () => {
    http.expectOne(`${url}/actual`).flush(null, { status: 404, statusText: 'Not Found' });
    fixture.detectChanges();
    expect(fixture.nativeElement.textContent).toContain('todavía no está habilitada');
    expect(fixture.nativeElement.querySelector('a').getAttribute('href')).toBe('/ventas');
  });
});
