package com.munaqfit.backend;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.munaqfit.backend.dto.CheckoutDTO;
import com.munaqfit.backend.model.*;
import com.munaqfit.backend.repository.*;
import com.munaqfit.backend.security.JwtTokenProvider;
import com.munaqfit.backend.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named="MP_TEST_DATABASE_URL",matches=".*munaqfit_mp_sandbox_test.*")
@SpringBootTest(properties={"spring.config.import=", "spring.datasource.url=${MP_TEST_DATABASE_URL}",
        "spring.jpa.show-sql=false", "app.rate-limit.login.max-requests=1000", "app.checkout.mantenimiento=false", "app.mercadopago.webhook-secret=", "app.mercadopago.public-key=APP_USR-test", "app.mercadopago.access-token=APP_USR-test"})
@AutoConfigureMockMvc @Transactional
class BasesIntegranteUnoIntegrationTest {
    @Autowired MockMvc mvc;@Autowired ObjectMapper json;@Autowired JdbcTemplate db;@Autowired JwtTokenProvider jwt;
    @Autowired SesionPagoRepository sesiones;@Autowired CheckoutTransacciones tx;@Autowired jakarta.persistence.EntityManager em;
    @Autowired WebhookBuzonRepository buzon;@Autowired IntentoPagoRepository intentos;@Autowired MercadoPagoCheckoutService checkout;
    @MockitoBean MercadoPagoGateway gateway;
    String empleado,admin;long bebida;
    @BeforeEach void preparar(){empleado="Bearer "+jwt.generateToken("87654321","EMPLEADO");admin="Bearer "+jwt.generateToken("12345678","ADMIN");
        bebida=db.queryForObject("SELECT id FROM bebida WHERE nombre='Atomic'",Long.class);}
    ObjectNode pedido(){var p=json.createObjectNode();p.put("solicitudId",UUID.randomUUID().toString());p.put("nombre","Cliente de prueba");p.put("celular","999888777");p.put("terminosVersion","sandbox-v1");p.put("aceptaTerminos",true);
        p.putArray("detalles").addObject().put("bebidaId",bebida).put("cantidad",1);return p;}
    JsonNode crear(ObjectNode p)throws Exception{return json.readTree(mvc.perform(post("/api/public/tienda/pedidos").contentType("application/json").content(p.toString()))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());}
    String token(JsonNode s){return s.path("urlPago").asText().replaceAll(".*/pagar/","");}
    JsonNode registrarCliente()throws Exception{return json.readTree(mvc.perform(post("/api/auth/cliente/registro").contentType("application/json")
            .content("{\"nombre\":\"Cliente QA\",\"celular\":\"999888777\",\"email\":\""+UUID.randomUUID()+"@example.com\",\"password\":\"Prueba12345\"}"))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());}
    void aprobar(){when(gateway.ejecutar(any())).thenAnswer(inv->{CheckoutDTO.Operacion op=inv.getArgument(0);var req=json.readTree(op.solicitudProveedor());
        var o=json.createObjectNode();o.put("id","ORD"+op.idempotencyKey());o.put("external_reference",req.path("external_reference").asText());o.put("status","processed");o.put("status_detail","accredited");
        o.put("total_amount",req.path("total_amount").asText());o.put("total_paid_amount",req.path("total_amount").asText());o.put("currency","PEN");
        var p=o.putObject("transactions").putArray("payments").addObject();p.put("status","processed");p.put("status_detail","accredited");p.put("paid_amount",req.path("total_amount").asText());p.putObject("payment_method").put("id","yape");return o;});}
    @Test void invitadoSinCorreoCreaSoloUnaVentaYNoExponeContacto()throws Exception{
        var p=pedido();var s=crear(p);var repetida=crear(p);
        assertThat(s.path("ventaId")).isEqualTo(repetida.path("ventaId"));assertThat(s.path("tipoVenta").asText()).isEqualTo("RECOJO");
        assertThat(s.path("estadoPreparacion").asText()).isEqualTo("NO_INICIADO");
        mvc.perform(get("/api/public/pagos/"+token(s))).andExpect(status().isOk()).andExpect(jsonPath("$.contactoCelular").doesNotExist());
        mvc.perform(get("/api/admin/ventas").header("Authorization",admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[?(@.id=="+s.path("ventaId").asLong()+")]").isNotEmpty());
    }
    @Test void webhookSinFirmaConfiguradaDevuelve503SinRegistrarEventos()throws Exception{
        long antes=buzon.count();
        mvc.perform(post("/api/mercadopago/webhook")).andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.status").value(503));
        assertThat(buzon.count()).isEqualTo(antes);
    }
    @Test void rechazaContactoInvalidoYCantidadesSinStock()throws Exception{
        var p=pedido();p.put("celular","123");mvc.perform(post("/api/public/tienda/pedidos").contentType("application/json").content(p.toString())).andExpect(status().isBadRequest());
        p.put("celular","999888777");p.put("terminosVersion","sandbox-v1");p.put("aceptaTerminos",true);db.update("UPDATE producto SET stock_actual=0 WHERE nombre='Naranja'");
        mvc.perform(post("/api/public/tienda/pedidos").contentType("application/json").content(p.toString())).andExpect(status().isBadRequest());
    }
    @Test void soloPagoConfirmadoHabilitaPreparacionYNoSeSaltanEtapas()throws Exception{
        var s=crear(pedido());long id=s.path("ventaId").asLong();
        mvc.perform(put("/api/empleado/preparacion/"+id).header("Authorization",empleado).contentType("application/json")
                .content("{\"estado\":\"EN_PREPARACION\",\"estadoAnterior\":\"POR_PREPARAR\"}")).andExpect(status().isConflict());
        aprobar();mvc.perform(post("/api/public/pagos/"+token(s)+"/pagar").contentType("application/json").content("{\"intentoId\":\""+UUID.randomUUID()+"\",\"metodo\":\"YAPE\",\"token\":\"ficticio\",\"email\":\"test_payer@example.com\",\"celular\":\"111111111\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estadoPreparacion").value("POR_PREPARAR"));
        mvc.perform(put("/api/empleado/preparacion/"+id).header("Authorization",empleado).contentType("application/json")
                .content("{\"estado\":\"ENTREGADO\",\"estadoAnterior\":\"POR_PREPARAR\"}")).andExpect(status().isConflict());
        String anterior="POR_PREPARAR";for(String siguiente:new String[]{"EN_PREPARACION","LISTO","ENTREGADO"}){
            mvc.perform(put("/api/empleado/preparacion/"+id).header("Authorization",empleado).contentType("application/json")
                .content("{\"estado\":\""+siguiente+"\",\"estadoAnterior\":\""+anterior+"\"}")).andExpect(status().isOk());anterior=siguiente;}
        mvc.perform(get("/api/public/pagos/"+token(s))).andExpect(jsonPath("$.estadoPreparacion").value("ENTREGADO"));
    }
    @Test void clienteNoAccedeACajaYSoloConsultaSusPedidos()throws Exception{
        var c=registrarCliente();String auth="Bearer "+c.path("token").asText();
        mvc.perform(get("/actuator/metrics").header("Authorization",auth)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/ventas").header("Authorization",auth)).andExpect(status().isForbidden());
        mvc.perform(get("/api/empleado/preparacion").header("Authorization",auth)).andExpect(status().isForbidden());
        mvc.perform(post("/api/mercadopago/sesiones").header("Authorization",auth).contentType("application/json").content("{}")).andExpect(status().isForbidden());
        mvc.perform(post("/api/cliente/pedidos").header("Authorization",auth).contentType("application/json").content(pedido().toString())).andExpect(status().isOk());
        mvc.perform(get("/api/cliente/pedidos").header("Authorization",auth)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        var otro=registrarCliente();mvc.perform(get("/api/cliente/pedidos").header("Authorization","Bearer "+otro.path("token").asText()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }
    @Test void refreshEsDeUnUsoYLogoutRevocaAccessYRefresh()throws Exception{
        var c=registrarCliente();String viejo=c.path("refreshToken").asText();
        var nuevo=json.readTree(mvc.perform(post("/api/auth/cliente/refresh").contentType("application/json").content("{\"refreshToken\":\""+viejo+"\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        mvc.perform(post("/api/auth/cliente/refresh").contentType("application/json").content("{\"refreshToken\":\""+viejo+"\"}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/logout").header("Authorization","Bearer "+nuevo.path("token").asText())).andExpect(status().isOk());
        mvc.perform(get("/api/cliente/perfil").header("Authorization","Bearer "+nuevo.path("token").asText())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/cliente/refresh").contentType("application/json").content("{\"refreshToken\":\""+nuevo.path("refreshToken").asText()+"\"}")).andExpect(status().isUnauthorized());
    }
    @Test void efectivoRepetidoNoDuplicaStockNiPago()throws Exception{
        var p=json.createObjectNode();var r=p.putObject("pedido");r.put("solicitudId",UUID.randomUUID().toString());r.put("tipoVenta","RECOJO");
        r.putArray("detalles").addObject().put("bebidaId",bebida).put("cantidad",1);p.put("montoRecibido",20);
        long id=0;for(int n=0;n<2;n++){var respuesta=mvc.perform(post("/api/empleado/ventas/efectivo").header("Authorization",empleado).contentType("application/json").content(p.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.vuelto").value(1.12)).andReturn().getResponse().getContentAsString();
            long actual=json.readTree(respuesta).path("ventaId").asLong();if(n==0)id=actual;else assertThat(actual).isEqualTo(id);}
        assertThat(db.queryForObject("SELECT COUNT(*) FROM pago WHERE venta_id=?",Integer.class,id)).isEqualTo(1);
    }
    @Test void reservaWebVencidaDevuelveIngredientesUnaSolaVez()throws Exception{
        BigDecimal antes=db.queryForObject("SELECT stock_actual FROM producto WHERE nombre='Naranja'",BigDecimal.class);var s=crear(pedido());
        var sesion=sesiones.findById(s.path("sesionId").asLong()).orElseThrow();sesion.setExpiraEn(LocalDateTime.now().minusMinutes(1));em.flush();
        tx.vencer(sesion.getId());tx.vencer(sesion.getId());em.flush();
        assertThat(db.queryForObject("SELECT stock_actual FROM producto WHERE nombre='Naranja'",BigDecimal.class)).isEqualByComparingTo(antes);
        mvc.perform(get("/api/public/pagos/"+token(s))).andExpect(jsonPath("$.estadoVenta").value("CANCELADO"));
    }
    @Test void trabajadorDeWebhookConfirmaSinPantallasAbiertasYNoDuplica()throws Exception{
        var s=crear(pedido());when(gateway.ejecutar(any())).thenThrow(new org.springframework.web.client.ResourceAccessException("timeout"));
        mvc.perform(post("/api/public/pagos/"+token(s)+"/pagar").contentType("application/json").content("{\"intentoId\":\""+UUID.randomUUID()+"\",\"metodo\":\"YAPE\",\"token\":\"ficticio\",\"email\":\"test_payer@example.com\",\"celular\":\"111111111\"}"))
                .andExpect(status().isOk());
        var request=json.readTree(db.queryForObject("SELECT solicitud_proveedor FROM intento_pago WHERE sesion_id=?",String.class,s.path("sesionId").asLong()));
        var order=(ObjectNode)json.readTree("{\"id\":\"ORDWEBHOOKTEST\",\"status\":\"processed\",\"status_detail\":\"accredited\",\"total_amount\":\"18.88\",\"total_paid_amount\":\"18.88\",\"currency\":\"PEN\",\"transactions\":{\"payments\":[{\"status\":\"processed\",\"status_detail\":\"accredited\",\"paid_amount\":\"18.88\",\"payment_method\":{\"id\":\"yape\"}}]}}");
        order.put("external_reference",request.path("external_reference").asText());when(gateway.consultarOrder("ORDWEBHOOKTEST")).thenReturn(order);
        var evento=new WebhookBuzon();evento.setId(UUID.randomUUID().toString());evento.setOrderId("ORDWEBHOOKTEST");evento.setProximoIntento(LocalDateTime.now().minusSeconds(1));buzon.saveAndFlush(evento);
        var worker=new CheckoutMantenimiento(buzon,gateway,tx,sesiones,intentos,checkout);worker.ejecutar();worker.ejecutar();
        em.flush();assertThat(db.queryForObject("SELECT COUNT(*) FROM pago WHERE venta_id=?",Integer.class,s.path("ventaId").asLong())).isEqualTo(1);
        assertThat(db.queryForObject("SELECT estado FROM venta WHERE id=?",String.class,s.path("ventaId").asLong())).isEqualTo("PAGADO");
    }

    @Test void terminosSeValidanAntesDeReservarYSeConservanEnReintento()throws Exception {
        var p=pedido();p.put("aceptaTerminos",false);
        long antes=db.queryForObject("SELECT COUNT(*) FROM venta",Long.class);
        mvc.perform(post("/api/public/tienda/pedidos").contentType("application/json").content(p.toString()))
            .andExpect(status().isBadRequest());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM venta",Long.class)).isEqualTo(antes);
        p.put("aceptaTerminos",true);p.put("terminosVersion","inexistente");
        mvc.perform(post("/api/public/tienda/pedidos").contentType("application/json").content(p.toString()))
            .andExpect(status().isBadRequest());
        p.put("terminosVersion","sandbox-v1");var creado=crear(p);
        db.update("UPDATE terminos_version SET activo=0 WHERE version='sandbox-v1'");
        assertThat(crear(p).path("ventaId")).isEqualTo(creado.path("ventaId"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM aceptacion_terminos WHERE venta_id=?",Integer.class,creado.path("ventaId").asLong())).isEqualTo(1);
    }
    JsonNode pedidoCliente(ObjectNode p,String auth)throws Exception {
        return json.readTree(mvc.perform(post("/api/cliente/pedidos").header("Authorization",auth).contentType("application/json").content(p.toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }
    @Test void cumpleaniosReservaUnaVezYCancelarLiberaConImporteInmutable()throws Exception {
        var c=registrarCliente();long id=c.path("cliente").path("id").asLong();
        db.update("UPDATE cliente_cuenta SET fecha_nacimiento=? WHERE id=?",java.time.LocalDate.now(java.time.ZoneId.of("America/Lima")).minusYears(25),id);
        String auth="Bearer "+c.path("token").asText();var p=pedido();var uno=pedidoCliente(p,auth);
        assertThat(uno.path("descuento").decimalValue()).isEqualByComparingTo("4.80");
        assertThat(uno.path("total").decimalValue()).isEqualByComparingTo("13.22");
        assertThat(pedidoCliente(p,auth).path("ventaId")).isEqualTo(uno.path("ventaId"));
        assertThat(pedidoCliente(pedido(),auth).path("descuento").decimalValue()).isEqualByComparingTo("0");
        tx.cancelar(uno.path("sesionId").asLong(),"87654321");em.flush();
        var nuevo=pedidoCliente(pedido(),auth);assertThat(nuevo.path("descuento").decimalValue()).isEqualByComparingTo("4.80");
        assertThat(db.queryForObject("SELECT COUNT(*) FROM beneficio_canje WHERE cliente_cuenta_id=? AND estado='RESERVADO'",Integer.class,id)).isEqualTo(1);
    }
    @Test void decimaCompraSoloCuentaPagadasYAplicaUnaVezAlConfirmar()throws Exception {
        var c=registrarCliente();long id=c.path("cliente").path("id").asLong();
        var cuenta=em.find(ClienteCuenta.class,id);
        for(int n=0;n<9;n++) {var v=new Venta();v.setClienteCuenta(cuenta);v.setOrigen(Venta.Origen.WEB);v.setNumeroPedido("QA-DECIMO-"+UUID.randomUUID().toString().substring(0,12));v.setEstado(Venta.EstadoVenta.PAGADO);em.persist(v);}
        em.flush();String auth="Bearer "+c.path("token").asText();
        mvc.perform(get("/api/cliente/beneficios").header("Authorization",auth)).andExpect(status().isOk()).andExpect(jsonPath("$.porcentaje").value(25));
        var s=pedidoCliente(pedido(),auth);assertThat(s.path("total").decimalValue()).isEqualByComparingTo("14.16");
        assertThat(s.path("beneficioCodigo").asText()).isEqualTo("DECIMO_PEDIDO");
        aprobar();String pago="{\"intentoId\":\""+UUID.randomUUID()+"\",\"metodo\":\"YAPE\",\"token\":\"ficticio\",\"email\":\"test_payer@example.com\",\"celular\":\"111111111\"}";
        for(int n=0;n<2;n++)mvc.perform(post("/api/public/pagos/"+token(s)+"/pagar").contentType("application/json").content(pago)).andExpect(status().isOk());
        assertThat(db.queryForObject("SELECT estado FROM beneficio_canje WHERE venta_id=?",String.class,s.path("ventaId").asLong())).isEqualTo("APLICADO");
        assertThat(pedidoCliente(pedido(),auth).path("descuento").decimalValue()).isEqualByComparingTo("0");
    }
    @Test void desdeDiecinueveBebidasExigeCoordinacionSinCrearVenta()throws Exception {
        var p=pedido();((ObjectNode)p.path("detalles").get(0)).put("cantidad",19);
        long antes=db.queryForObject("SELECT COUNT(*) FROM venta",Long.class);
        mvc.perform(post("/api/public/tienda/pedidos").contentType("application/json").content(p.toString())).andExpect(status().isConflict());
        assertThat(db.queryForObject("SELECT COUNT(*) FROM venta",Long.class)).isEqualTo(antes);
        var eval=json.createObjectNode();eval.set("detalles",p.path("detalles"));
        mvc.perform(post("/api/public/tienda/evaluacion").contentType("application/json").content(eval.toString()))
            .andExpect(status().isOk()).andExpect(jsonPath("$.contactoUrl").value("https://www.instagram.com/munaq.fit/"));
    }
}
