package com.munaqfit.backend.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.munaqfit.backend.config.MercadoPagoConfig;
import com.munaqfit.backend.dto.CheckoutDTO;
import org.junit.jupiter.api.Test;
import org.springframework.http.*;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class MercadoPagoGatewayTest {
    private final ObjectMapper json=new ObjectMapper();
    static ObjectNode aprobada(ObjectMapper mapper) throws Exception {
        return (ObjectNode) mapper.readTree("""
            {"id":"ORD-TEST","external_reference":"MF-SANDBOX-test","status":"processed","status_detail":"accredited",
             "total_amount":"18.88","total_paid_amount":"18.88","currency":"PEN",
             "transactions":{"payments":[{"paid_amount":"18.88","status":"processed","status_detail":"accredited","payment_method":{"id":"yape"}}]}}
            """);
    }
    @Test void soloConfirmaResultadoCompletoConMontoYReferenciaCorrectos() throws Exception {
        assertThat(MercadoPagoGateway.aprobada(aprobada(json),new BigDecimal("18.88"),"MF-SANDBOX-test","YAPE")).isTrue();
        assertThat(MercadoPagoGateway.aprobada(aprobada(json),new BigDecimal("19"),"MF-SANDBOX-test","YAPE")).isFalse();
        assertThat(MercadoPagoGateway.aprobada(aprobada(json),new BigDecimal("18.88"),"otro-pedido","YAPE")).isFalse();
    }
    @Test void rechazaResultadosRealesIncompletosOEnOtraMoneda() throws Exception {
        ObjectNode order=aprobada(json); order.put("live_mode",true);
        assertThat(MercadoPagoGateway.aprobada(order,new BigDecimal("18.88"),"MF-SANDBOX-test","YAPE")).isFalse();
        order.put("live_mode",false); order.put("currency","USD");
        assertThat(MercadoPagoGateway.aprobada(order,new BigDecimal("18.88"),"MF-SANDBOX-test","YAPE")).isFalse();
        order.put("currency","PEN"); order.remove("total_paid_amount");
        assertThat(MercadoPagoGateway.aprobada(order,new BigDecimal("18.88"),"MF-SANDBOX-test","YAPE")).isFalse();
    }
    @Test void noAceptaSoloElEstadoDeLaOrderSinElPagoAcreditado() throws Exception {
        ObjectNode order=aprobada(json); ((ObjectNode)order.path("transactions").path("payments").path(0)).put("status","pending");
        assertThat(MercadoPagoGateway.aprobada(order,new BigDecimal("18.88"),"MF-SANDBOX-test","YAPE")).isFalse();
    }
    @Test void enviaLaMismaClaveYCuerpoAlReintentarUnaRespuestaIncierta() throws Exception {
        MercadoPagoConfig config=mock(MercadoPagoConfig.class); when(config.getAccessToken()).thenReturn("APP_USR-test");
        RestClient.Builder builder=RestClient.builder().baseUrl("https://api.mercadopago.com");
        MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        MercadoPagoGateway gateway=new MercadoPagoGateway(config,json,builder.build());
        CheckoutDTO.Operacion op=new CheckoutDTO.Operacion(1L,1L,"misma-clave",null,"{\"type\":\"online\"}","PROCESANDO");
        server.expect(requestTo("https://api.mercadopago.com/v1/orders")).andExpect(header("X-Idempotency-Key","misma-clave"))
                .andExpect(content().json(op.solicitudProveedor())).andRespond(withServerError());
        server.expect(requestTo("https://api.mercadopago.com/v1/orders")).andExpect(header("X-Idempotency-Key","misma-clave"))
                .andExpect(content().json(op.solicitudProveedor())).andRespond(withSuccess(aprobada(json).toString(),MediaType.APPLICATION_JSON));
        assertThatThrownBy(()->gateway.ejecutar(op)).isInstanceOf(org.springframework.web.client.RestClientException.class);
        assertThat(gateway.ejecutar(op).path("id").asText()).isEqualTo("ORD-TEST"); server.verify();
    }
    @Test void rechazaCelularesRealesAntesDeLlamarAlProveedor() {
        MercadoPagoGateway gateway=new MercadoPagoGateway(mock(MercadoPagoConfig.class),json);
        var datos=new CheckoutDTO.Pagar("test","YAPE","token","test@example.com","999888777",null,null,null,null,null);
        assertThatThrownBy(()->gateway.validarTokenPrueba(datos)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void rechazaUnaTarjetaRealAntesDeCrearLaOrder() {
        MercadoPagoConfig config=mock(MercadoPagoConfig.class); when(config.getPublicKey()).thenReturn("test-key");
        RestClient.Builder builder=RestClient.builder().baseUrl("https://api.mercadopago.com");
        MockRestServiceServer server=MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.mercadopago.com/v1/card_tokens/tok?public_key=test-key"))
                .andRespond(withSuccess("{\"first_six_digits\":\"411111\",\"last_four_digits\":\"1111\"}",MediaType.APPLICATION_JSON));
        MercadoPagoGateway gateway=new MercadoPagoGateway(config,json,builder.build());
        var datos=new CheckoutDTO.Pagar("test","TARJETA","tok","test@example.com",null,"visa","credit_card",null,null,1);
        assertThatThrownBy(()->gateway.validarTokenPrueba(datos)).isInstanceOf(IllegalArgumentException.class); server.verify();
    }
}
