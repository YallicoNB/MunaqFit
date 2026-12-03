package com.munaqfit.backend.service;
import com.munaqfit.backend.repository.*;
import com.munaqfit.backend.model.*;
import org.springframework.stereotype.Component;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import java.time.LocalDateTime;
import java.util.List;
@Component @ConditionalOnProperty(name="app.checkout.mantenimiento",havingValue="true",matchIfMissing=true)
public class CheckoutMantenimiento {
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(CheckoutMantenimiento.class);
    private final WebhookBuzonRepository buzon;private final MercadoPagoGateway gateway;private final CheckoutTransacciones tx;
    private final SesionPagoRepository sesiones;private final IntentoPagoRepository intentos;private final MercadoPagoCheckoutService checkout;
    public CheckoutMantenimiento(WebhookBuzonRepository buzon,MercadoPagoGateway gateway,CheckoutTransacciones tx,
            SesionPagoRepository sesiones,IntentoPagoRepository intentos,MercadoPagoCheckoutService checkout){
        this.buzon=buzon;this.gateway=gateway;this.tx=tx;this.sesiones=sesiones;this.intentos=intentos;this.checkout=checkout;}
    @Scheduled(fixedDelayString="${app.checkout.intervalo-ms:30000}",initialDelay=30000)
    public void ejecutar(){
        for(var e:buzon.findTop20ByProcesadoFalseAndProximoIntentoBeforeOrderByCreadoEnAsc(LocalDateTime.now())){
            try{var order=gateway.consultarOrder(e.getOrderId());var op=tx.porOrder(order);if(op!=null)tx.aplicar(op,order,null);e.setProcesado(true);}
            catch(Exception ex){e.setIntentos(e.getIntentos()+1);e.setProximoIntento(LocalDateTime.now().plusSeconds(Math.min(3600,30L*(1L<<Math.min(e.getIntentos(),6)))));log.warn("Webhook pendiente de conciliacion; intento {}",e.getIntentos());}
            buzon.save(e);
        }
        for(var i:intentos.findTop20ByEstadoInOrderByIdAsc(List.of(IntentoPago.Estado.PROCESANDO,IntentoPago.Estado.PENDIENTE))){
            try{checkout.reconciliar(i.getId());}catch(Exception ex){log.warn("Intento sandbox pendiente de conciliacion: {}",i.getId());}
        }
        for(var s:sesiones.findTop20ByExpiraEnBeforeAndVentaEstadoAndVentaOrigenOrderByIdAsc(LocalDateTime.now(),Venta.EstadoVenta.PENDIENTE,Venta.Origen.WEB)){
            try{tx.vencer(s.getId());}catch(Exception ex){log.warn("Reserva pendiente de revision: {}",s.getId());}
        }
    }
}
