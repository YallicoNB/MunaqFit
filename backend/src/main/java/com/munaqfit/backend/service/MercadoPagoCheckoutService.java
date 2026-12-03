package com.munaqfit.backend.service;

import com.munaqfit.backend.dto.CheckoutDTO;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import java.util.Set;

@Service
public class MercadoPagoCheckoutService {
    private final CheckoutTransacciones tx;
    private final MercadoPagoGateway gateway;
    public MercadoPagoCheckoutService(CheckoutTransacciones tx, MercadoPagoGateway gateway) { this.tx=tx; this.gateway=gateway; }
    public CheckoutDTO.Sesion crear(CheckoutDTO.Crear datos, String dni) {
        try { return tx.crear(datos,dni); }
        catch (DataIntegrityViolationException conflicto) {
            // Una solicitud concurrente pudo confirmar antes. La primera transaccion ya se revirtio.
            return tx.crear(datos,dni);
        }
    }
    public CheckoutDTO.Sesion crearWeb(com.munaqfit.backend.dto.TiendaDTO.Pedido datos,String sujeto) {
        try{return tx.crearWeb(datos,sujeto);}
        catch(DataIntegrityViolationException ex){return tx.crearWeb(datos,sujeto);}
    }
    public CheckoutDTO.Sesion pagar(String token, CheckoutDTO.Pagar datos) {
        CheckoutDTO.Sesion actual=tx.consultar(token);
        if("PAGADO".equals(actual.estadoVenta())) return actual;
        CheckoutDTO.Operacion pendiente=tx.pendiente(token);
        if(pendiente!=null) { sincronizar(pendiente); return tx.consultar(token); }
        gateway.validarTokenPrueba(datos);
        CheckoutDTO.Operacion op = tx.preparar(token,datos);
        sincronizar(op); return tx.consultar(token);
    }
    public CheckoutDTO.Sesion estado(String token) {
        CheckoutDTO.Operacion op = tx.pendiente(token);
        if (op != null) sincronizar(op);
        return tx.consultar(token);
    }
    public CheckoutDTO.Sesion caja(Long id, String dni) {
        CheckoutDTO.Operacion op=tx.pendienteCaja(id,dni);
        if(op!=null) sincronizar(op);
        return tx.consultarCaja(id,dni);
    }
    public void reconciliar(Long id){var op=tx.intento(id);if(op!=null)sincronizar(op);}
    private void sincronizar(CheckoutDTO.Operacion op) {
        if (Set.of("APROBADO","RECHAZADO","ERROR").contains(op.estado())) return;
        try { tx.aplicar(op,gateway.ejecutar(op),null); }
        catch (MercadoPagoGateway.Rechazo e) { tx.aplicar(op,null,e.getMessage()); }
        catch (org.springframework.web.client.RestClientException e) {
            // No se conoce el resultado. Se mantiene la solicitud durable y su clave para reconciliarla.
        }
    }
}
