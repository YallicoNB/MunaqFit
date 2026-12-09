import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { MercadoPagoService } from './mercadopago.service';

describe('Carga controlada del SDK Mercado Pago',()=>{
  let service:MercadoPagoService;let script:HTMLScriptElement;let insertar:jasmine.Spy;
  const instancias:string[]=[];
  class SDKPrueba {
    constructor(key:string,opciones:{locale:string}){instancias.push(`${key}:${opciones.locale}`);}
    yape(){return {create:async()=>({id:'ficticio'})};}
    bricks(){return {create:async()=>({unmount:async()=>undefined})};}
  }
  beforeEach(()=>{
    delete window.MercadoPago;instancias.length=0;
    TestBed.configureTestingModule({providers:[provideHttpClient()]});service=TestBed.inject(MercadoPagoService);
    insertar=spyOn(document.head,'appendChild').and.callFake(<T extends Node>(n:T):T=>{script=n as unknown as HTMLScriptElement;return n;});
  });
  afterEach(()=>delete window.MercadoPago);
  it('reutiliza una carga concurrente y crea clientes con locale peruano',async()=>{
    const a=service.cliente('llave-a'),b=service.cliente('llave-b');
    expect(insertar).toHaveBeenCalledTimes(1);expect(script.src).toBe('https://sdk.mercadopago.com/js/v2');
    window.MercadoPago=SDKPrueba;script.dispatchEvent(new Event('load'));
    await Promise.all([a,b]);expect(instancias).toEqual(['llave-a:es-PE','llave-b:es-PE']);
  });
  it('informa error de red y permite reintentar la carga',async()=>{
    const fallida=service.cliente('llave-qa');const rechazo=expectAsync(fallida).toBeRejectedWithError(/No se pudo cargar/);
    script.dispatchEvent(new Event('error'));await rechazo;
    const nueva=service.cliente('llave-qa');expect(insertar).toHaveBeenCalledTimes(2);
    window.MercadoPago=SDKPrueba;script.dispatchEvent(new Event('load'));await nueva;expect(instancias.length).toBe(1);
  });
  it('rechaza un script cargado que no expone el SDK',async()=>{
    const p=service.cliente('llave-qa');const rechazo=expectAsync(p).toBeRejectedWithError('SDK no disponible');
    script.dispatchEvent(new Event('load'));await rechazo;
  });
  it('no agrega scripts cuando el SDK ya esta disponible',async()=>{
    window.MercadoPago=SDKPrueba;await service.cliente('llave-qa');expect(insertar).not.toHaveBeenCalled();
    expect(instancias).toEqual(['llave-qa:es-PE']);
  });
});
