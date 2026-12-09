package com.munaqfit.backend.service;
import com.munaqfit.backend.model.Producto;
import org.junit.jupiter.api.*;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AlertaSseServiceTest {
    AlertaSseService service;MockMvc mvc;AtomicBoolean autorizado;
    @RestController static class FlujoPrueba {
        final AlertaSseService service;final AtomicBoolean permiso;
        FlujoPrueba(AlertaSseService service,AtomicBoolean permiso){this.service=service;this.permiso=permiso;}
        @GetMapping("/prueba-alertas") SseEmitter abrir(){return service.suscribir(permiso::get);}
    }
    @BeforeEach void preparar(){service=new AlertaSseService();autorizado=new AtomicBoolean(true);
        mvc=MockMvcBuilders.standaloneSetup(new FlujoPrueba(service,autorizado)).build();}
    @AfterEach void cerrar(){service.detener();if(TransactionSynchronizationManager.isSynchronizationActive())TransactionSynchronizationManager.clearSynchronization();}
    Producto producto(){var p=new Producto();p.setId(4L);p.setNombre("Insumo QA");p.setStockCritico(new BigDecimal("2"));p.setUnidadMedida(Producto.UnidadMedida.KG);return p;}
    @Test void flujoPublicaConexionStockCriticoYRecuperado()throws Exception{
        var r=mvc.perform(get("/prueba-alertas")).andExpect(request().asyncStarted()).andReturn();
        assertThat(r.getResponse().getContentAsString()).contains("event:conectado");
        service.notificarStockCritico(producto(),new BigDecimal("1.500"));
        String datos=r.getResponse().getContentAsString();assertThat(datos).contains("event:stock-critico","\"productoId\":4","\"tipo\":\"CRITICO\"","1.5 KG");
        service.notificarStockRecuperado(producto(),new BigDecimal("3"));
        assertThat(r.getResponse().getContentAsString()).contains("event:stock-recuperado","\"tipo\":\"RECUPERADO\"");
    }
    @Test void sesionRevocadaDejaDeRecibirDatos()throws Exception{
        var r=mvc.perform(get("/prueba-alertas")).andReturn();autorizado.set(false);
        service.notificarStockCritico(producto(),BigDecimal.ZERO);
        assertThat(r.getResponse().getContentAsString()).contains("conectado").doesNotContain("stock-critico");
    }
    @Test void datosOpcionalesNoRompenLaNotificacion()throws Exception{
        var r=mvc.perform(get("/prueba-alertas")).andReturn();var p=producto();p.setUnidadMedida(null);p.setStockCritico(null);
        service.notificarStockCritico(p,null);
        assertThat(r.getResponse().getContentAsString()).contains("\"stockActual\":null","\"unidad\":\"\"","\"stockCritico\":null");
    }
    @Test void soloSeNotificaDespuesDelCommit(){
        AtomicBoolean enviada=new AtomicBoolean(false);TransactionSynchronizationManager.initSynchronization();
        service.notificarTrasCommit(()->enviada.set(true));assertThat(enviada).isFalse();
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        assertThat(enviada).isTrue();
    }
    @Test void rollbackNoPublicaUnaAlertaFalsa(){
        AtomicBoolean enviada=new AtomicBoolean(false);TransactionSynchronizationManager.initSynchronization();
        service.notificarTrasCommit(()->enviada.set(true));
        TransactionSynchronizationManager.getSynchronizations().forEach(s->s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        assertThat(enviada).isFalse();
    }
    @Test void sinTransaccionLaNotificacionEsInmediata(){
        AtomicBoolean enviada=new AtomicBoolean(false);service.notificarTrasCommit(()->enviada.set(true));assertThat(enviada).isTrue();
        service.notificarStockRecuperado(producto(),BigDecimal.TEN);
    }
}
