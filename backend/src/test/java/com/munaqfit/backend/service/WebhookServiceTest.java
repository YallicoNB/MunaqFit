package com.munaqfit.backend.service;
import com.munaqfit.backend.config.MercadoPagoConfig;
import com.munaqfit.backend.model.WebhookBuzon;
import com.munaqfit.backend.repository.WebhookBuzonRepository;
import org.junit.jupiter.api.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.HexFormat;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
class WebhookServiceTest {
    MercadoPagoConfig config;WebhookBuzonRepository buzon;WebhookService service;
    @BeforeEach void preparar(){config=mock(MercadoPagoConfig.class);buzon=mock(WebhookBuzonRepository.class);when(config.getWebhookSecret()).thenReturn("secreto-de-prueba");service=new WebhookService(config,buzon);}
    String firma(String id,String request,long ts)throws Exception{
        return firmaLiteral(id.toLowerCase(java.util.Locale.ROOT),request,ts);
    }
    String firmaLiteral(String id,String request,long ts)throws Exception{
        Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec("secreto-de-prueba".getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
        return "ts="+ts+",v1="+HexFormat.of().formatHex(mac.doFinal(("id:"+id+";request-id:"+request+";ts:"+ts+";").getBytes(StandardCharsets.UTF_8)));
    }
    @Test void aceptaManifestOriginalDelSdkSinAlterarElOrderId()throws Exception{
        long ts=Instant.now().getEpochSecond();service.recibir("ORDTEST123",firmaLiteral("ORDTEST123","req-1",ts),"req-1");
        verify(buzon).saveAndFlush(argThat(e->e.getOrderId().equals("ORDTEST123")));
    }
    @Test void firmaOriginalNoSirveParaOtroRecursoNiRequestId()throws Exception{
        long ts=Instant.now().getEpochSecond();String firma=firmaLiteral("ORDTEST123","req-1",ts);
        assertThatThrownBy(()->service.recibir("ORDOTRO123",firma,"req-1")).isInstanceOf(com.munaqfit.backend.exception.CustomExceptions.UnauthorizedException.class);
        assertThatThrownBy(()->service.recibir("ORDTEST123",firma,"req-2")).isInstanceOf(com.munaqfit.backend.exception.CustomExceptions.UnauthorizedException.class);
        verifyNoInteractions(buzon);
    }
    @Test void ambasConvencionesDeduplicanElMismoEvento()throws Exception{
        when(buzon.existsById(anyString())).thenReturn(false,true);long ts=Instant.now().getEpochSecond();
        service.recibir("ORDTEST123",firma("ORDTEST123","req-1",ts),"req-1");
        service.recibir("ORDTEST123",firmaLiteral("ORDTEST123","req-1",ts),"req-1");
        verify(buzon,times(1)).saveAndFlush(any(WebhookBuzon.class));
        var claves=org.mockito.ArgumentCaptor.forClass(String.class);verify(buzon,times(2)).existsById(claves.capture());
        assertThat(claves.getAllValues().get(0)).isEqualTo(claves.getAllValues().get(1));
    }
    @Test void validaFirmaYGuardaEventoAntesDeResponder()throws Exception{
        long ts=Instant.now().toEpochMilli();service.recibir("ORDTEST123",firma("ORDTEST123","req-1",ts),"req-1");
        verify(buzon).saveAndFlush(argThat(e->e.getOrderId().equals("ORDTEST123")&&!e.isProcesado()));
    }
    @Test void firmaFalsaNoEscribeNiConfirmaNada(){
        assertThatThrownBy(()->service.recibir("ORDTEST123","ts=1234567890,v1="+"a".repeat(64),"req-1")).isInstanceOf(com.munaqfit.backend.exception.CustomExceptions.UnauthorizedException.class);
        verifyNoInteractions(buzon);
    }
    @Test void firmaCorrectaNoSirveParaOtroRecurso()throws Exception{
        long ts=Instant.now().getEpochSecond();String firma=firma("ORDTEST123","req-1",ts);
        assertThatThrownBy(()->service.recibir("ORDOTRO123",firma,"req-1")).isInstanceOf(com.munaqfit.backend.exception.CustomExceptions.UnauthorizedException.class);verifyNoInteractions(buzon);
    }
    @Test void rechazaFirmaAntiguaAunqueSeaValida()throws Exception{
        long ts=Instant.now().getEpochSecond()-3600;String firma=firma("ORDTEST123","req-1",ts);
        assertThatThrownBy(()->service.recibir("ORDTEST123",firma,"req-1")).isInstanceOf(com.munaqfit.backend.exception.CustomExceptions.UnauthorizedException.class);
    }
    @Test void notificacionRepetidaSeReconoceSinInsertarDeNuevo()throws Exception{
        when(buzon.existsById(anyString())).thenReturn(true);long ts=Instant.now().getEpochSecond();
        service.recibir("ORDTEST123",firma("ORDTEST123","req-1",ts),"req-1");verify(buzon,never()).saveAndFlush(any(WebhookBuzon.class));
    }
}
