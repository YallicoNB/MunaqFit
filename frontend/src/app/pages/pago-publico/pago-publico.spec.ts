import { ChangeDetectorRef } from '@angular/core';
import { fakeAsync, tick } from '@angular/core/testing';
import { convertToParamMap, ActivatedRoute } from '@angular/router';
import { of, throwError } from 'rxjs';
import { PagoPublico } from './pago-publico';
import { CardAdditionalData, CardFormData, MercadoPagoService, SesionSandbox } from '../../service/mercadopago.service';

describe('PagoPublico sandbox', () => {
  let component: PagoPublico;
  let mp: jasmine.SpyObj<MercadoPagoService>;
  let cdr: jasmine.SpyObj<ChangeDetectorRef>;
  let callbacks: { onReady(): void; onSubmit(data: CardFormData, additional: CardAdditionalData): Promise<void> };
  const token = 'a'.repeat(64);
  const sesion: SesionSandbox = {
    sesionId: 1, ventaId: 1, numeroPedido: 'PED-TEST', estadoVenta: 'PENDIENTE', total: 18.88,
    expiraEn: '2030-01-01T00:00:00', expirada: false, urlPago: `/pagar/${token}`,
    publicKey: 'test-public-key', sandbox: true, items: [], intento: null,
  };
  const tarjeta: CardFormData = {
    token: 'token-ficticio', payment_method_id: 'master', installments: 3,
    payer: { email: 'test_payer@example.com', identification: { type: 'DNI', number: '12345678' } },
  };
  const pagada: SesionSandbox = { ...sesion, estadoVenta: 'PAGADO' };

  beforeEach(() => {
    mp = jasmine.createSpyObj('MercadoPagoService', ['consultar', 'sincronizar', 'pagar', 'cliente']);
    cdr = jasmine.createSpyObj('ChangeDetectorRef', ['detectChanges']);
    mp.consultar.and.returnValue(of({ ...sesion }));
    mp.pagar.and.returnValue(of(pagada));
    mp.cliente.and.resolveTo({
      yape: () => ({ create: async () => ({ id: 'yape-ficticio' }) }),
      bricks: () => ({ create: async (_tipo: string, _id: string, opciones: unknown) => {
        callbacks = (opciones as { callbacks: typeof callbacks }).callbacks;
        return { unmount: async () => undefined };
      } }),
    });
    component = new PagoPublico({ snapshot: { paramMap: convertToParamMap({ token }) } } as ActivatedRoute, mp, cdr);
    component.ngOnInit();
  });
  afterEach(() => component.ngOnDestroy());

  async function prepararTarjeta(): Promise<void> {
    await component.seleccionar('TARJETA');
    component.ngAfterViewChecked();
    // La creacion del Brick ocurre despues del render y de cargar el SDK.
    await Promise.resolve(); await Promise.resolve(); await Promise.resolve();
  }

  it('envia el tipo del segundo argumento del SDK y las cuotas elegidas', async () => {
    await prepararTarjeta();
    await callbacks.onSubmit(tarjeta, { paymentTypeId: 'credit_card' });
    expect(mp.pagar).toHaveBeenCalledWith(token, jasmine.objectContaining({
      token: 'token-ficticio', paymentTypeId: 'credit_card', paymentMethodId: 'master', cuotas: 3,
    }));
    expect(component.sesion?.estadoVenta).toBe('PAGADO');
  });

  it('rechaza la promesa del Brick cuando el proveedor rechaza para permitir reintentar', async () => {
    mp.pagar.and.returnValue(of({ ...sesion, intento: {
      intentoId: 'rechazado', estado: 'RECHAZADO', mensaje: 'Saldo insuficiente de prueba', proveedorId: 'ORDTEST',
    } }));
    await prepararTarjeta();
    await expectAsync(callbacks.onSubmit(tarjeta, { paymentTypeId: 'credit_card' })).toBeRejected();
    expect(component.enviando).toBeFalse();
    mp.pagar.and.returnValue(of(pagada));
    await callbacks.onSubmit(tarjeta, { paymentTypeId: 'credit_card' });
    expect(component.sesion?.estadoVenta).toBe('PAGADO');
  });

  it('recupera un pago aprobado tras perder la respuesta sin mostrar un error de cobro', async () => {
    mp.pagar.and.returnValue(throwError(() => new Error('Conexion interrumpida')));
    mp.sincronizar.and.returnValue(of(pagada));
    await component.pagarYape();
    expect(component.sesion?.estadoVenta).toBe('PAGADO');
    expect(component.error).toBe('');
    expect(mp.pagar).toHaveBeenCalledTimes(1);
  });

  it('impide otro envio mientras hay un resultado pendiente', async () => {
    component.sesion = { ...sesion, intento: {
      intentoId: 'pendiente', estado: 'PENDIENTE', mensaje: 'Consultando', proveedorId: 'ORDTEST',
    } };
    await component.pagarYape();
    expect(mp.pagar).not.toHaveBeenCalled();
    expect(mp.cliente).not.toHaveBeenCalled();
  });

  it('no acepta telefonos ni codigos de Yape reales', async () => {
    component.celular = '999888777'; component.otp = '654321';
    await component.pagarYape();
    expect(mp.cliente).not.toHaveBeenCalled();
    expect(component.error).toContain('ficticio');
  });

  it('no actualiza una vista destruida si el SDK termina despues', async () => {
    await prepararTarjeta();
    component.ngOnDestroy(); cdr.detectChanges.calls.reset();
    callbacks.onReady();
    expect(cdr.detectChanges).not.toHaveBeenCalled();
  });
  it('no muestra una cola ni consulta indefinidamente pagos historicos sin preparacion', fakeAsync(() => {
    component.ngOnDestroy();
    const historica={...pagada,estadoPreparacion:'NO_INICIADO' as const};
    mp.consultar.and.returnValue(of(historica));mp.sincronizar.and.returnValue(of(historica));
    component=new PagoPublico({snapshot:{paramMap:convertToParamMap({token})}} as ActivatedRoute,mp,cdr);
    component.ngOnInit();tick(15000);
    expect(component.tieneSeguimiento).toBeFalse();expect(mp.sincronizar).not.toHaveBeenCalled();
    component.ngOnDestroy();
  }));
  it('consulta preparacion activa y deja de consultar despues de entregar', fakeAsync(() => {
    component.ngOnDestroy();
    mp.consultar.and.returnValue(of({...pagada,estadoPreparacion:'EN_PREPARACION'}));
    mp.sincronizar.and.returnValue(of({...pagada,estadoPreparacion:'ENTREGADO'}));
    component=new PagoPublico({snapshot:{paramMap:convertToParamMap({token})}} as ActivatedRoute,mp,cdr);
    component.ngOnInit();tick(15000);
    expect(mp.sincronizar).toHaveBeenCalledTimes(1);expect(component.sesion?.estadoPreparacion).toBe('ENTREGADO');
    component.ngOnDestroy();
  }));
});
