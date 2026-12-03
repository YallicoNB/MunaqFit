package com.munaqfit.backend;

import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.munaqfit.backend.dto.CheckoutDTO;
import com.munaqfit.backend.security.JwtTokenProvider;
import com.munaqfit.backend.service.MercadoPagoGateway;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Ejecutar solo con MP_TEST_DATABASE_URL apuntando a la base aislada indicada. */
@EnabledIfEnvironmentVariable(named="MP_TEST_DATABASE_URL",matches=".*munaqfit_mp_sandbox_test.*")
@SpringBootTest(properties={"spring.config.import=", "spring.datasource.url=${MP_TEST_DATABASE_URL}",
        "spring.jpa.show-sql=false", "app.checkout.mantenimiento=false", "app.mercadopago.public-key=APP_USR-test", "app.mercadopago.access-token=APP_USR-test"})
@AutoConfigureMockMvc @Transactional
class CheckoutSandboxIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired JwtTokenProvider jwt;
    @Autowired jakarta.persistence.EntityManager entities;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
    @MockitoBean MercadoPagoGateway gateway;
    String auth;
    long bebida;
    @BeforeEach void preparar() {
        auth="Bearer "+jwt.generateToken("87654321","EMPLEADO");
        bebida=db.queryForObject("SELECT id FROM bebida WHERE nombre='Atomic'",Long.class);
    }
    private ObjectNode pedido() {
        ObjectNode node=json.createObjectNode(); node.put("solicitudId",UUID.randomUUID().toString()); node.put("tipoVenta","LOCAL");
        node.put("mesa",1); node.put("notas","PRUEBA AUTOMATIZADA SANDBOX");
        node.putArray("detalles").addObject().put("bebidaId",bebida).put("cantidad",1); return node;
    }
    private JsonNode crear(ObjectNode body) throws Exception {
        return json.readTree(mvc.perform(post("/api/mercadopago/sesiones").header("Authorization",auth)
                .contentType("application/json").content(body.toString())).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }
    private String token(JsonNode sesion) { return sesion.path("urlPago").asText().replaceAll(".*/pagar/",""); }
    private ObjectNode pago() {
        ObjectNode p=json.createObjectNode(); p.put("intentoId",UUID.randomUUID().toString()); p.put("metodo","YAPE");
        p.put("token","token-ficticio"); p.put("email","test_payer@example.com");p.put("celular","111111111");return p;
    }
    private void aprobar() {
        when(gateway.ejecutar(any())).thenAnswer(inv->respuestaAprobada(inv.getArgument(0)));
    }
    private ObjectNode respuestaAprobada(CheckoutDTO.Operacion op) throws Exception {
            JsonNode req=json.readTree(op.solicitudProveedor());
            ObjectNode order=json.createObjectNode(); order.put("id","ORD-"+op.idempotencyKey());order.put("external_reference",req.path("external_reference").asText());
            order.put("total_amount",req.path("total_amount").asText());order.put("total_paid_amount",req.path("total_amount").asText());
            order.put("status","processed");order.put("status_detail","accredited");order.put("currency","PEN");order.put("live_mode",false);
            ObjectNode payment=order.putObject("transactions").putArray("payments").addObject();payment.put("paid_amount",req.path("total_amount").asText());
            payment.put("status","processed");payment.put("status_detail","accredited");payment.putObject("payment_method").put("id",req.path("transactions").path("payments").path(0).path("payment_method").path("id").asText("yape"));return order;
    }
    @Test
    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void dosCobrosEnEfectivoConcurrentesDevuelvenElMismoPago() throws Exception {
        var solicitud=pedido();var cuerpo=json.createObjectNode();cuerpo.set("pedido",solicitud);cuerpo.put("montoRecibido",20);
        var workers=java.util.concurrent.Executors.newFixedThreadPool(2);
        var inicio=new java.util.concurrent.CyclicBarrier(2);
        java.util.concurrent.Callable<JsonNode> cobrar=()->{
            inicio.await(10,java.util.concurrent.TimeUnit.SECONDS);
            return json.readTree(mvc.perform(post("/api/empleado/ventas/efectivo").header("Authorization",auth)
                .contentType("application/json").content(cuerpo.toString())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        };
        try {
            var a=workers.submit(cobrar);var b=workers.submit(cobrar);
            var primero=a.get(20,java.util.concurrent.TimeUnit.SECONDS);var segundo=b.get(20,java.util.concurrent.TimeUnit.SECONDS);
            assertThat(primero.path("pagoId")).isEqualTo(segundo.path("pagoId"));
            assertThat(db.queryForObject("SELECT COUNT(*) FROM solicitud_caja WHERE solicitud_id=?",Integer.class,solicitud.path("solicitudId").asText())).isEqualTo(1);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM pago WHERE venta_id=?",Integer.class,primero.path("ventaId").asLong())).isEqualTo(1);
        } finally {
            workers.shutdownNow();workers.awaitTermination(10,java.util.concurrent.TimeUnit.SECONDS);
            new org.springframework.transaction.support.TransactionTemplate(transactionManager).executeWithoutResult(status->{
                var ids=db.queryForList("SELECT venta_id FROM solicitud_caja WHERE solicitud_id=?",Long.class,solicitud.path("solicitudId").asText());
                for(Long id:ids){
                    db.queryForList("SELECT producto_id,SUM(cantidad) AS cantidad FROM movimiento_inventario WHERE tipo_referencia='VENTA' AND referencia_id=? AND tipo_movimiento='SALIDA' GROUP BY producto_id",id)
                        .forEach(row->db.update("UPDATE producto SET stock_actual=stock_actual+?,version=version+1 WHERE id=?",row.get("cantidad"),row.get("producto_id")));
                    db.update("DELETE FROM solicitud_caja WHERE venta_id=?",id);db.update("DELETE FROM pago WHERE venta_id=?",id);
                    db.update("DELETE FROM preparacion_evento WHERE venta_id=?",id);
                    db.update("DELETE FROM movimiento_inventario WHERE tipo_referencia='VENTA' AND referencia_id=?",id);
                    db.update("DELETE FROM detalle_venta WHERE venta_id=?",id);db.update("DELETE FROM venta WHERE id=?",id);
                }
            });
        }
    }

    @Test void reintentarLaCreacionNoDuplicaVentaNiDescuentos() throws Exception {
        ObjectNode request=pedido(); BigDecimal stock=db.queryForObject("SELECT stock_actual FROM producto WHERE nombre='Naranja'",BigDecimal.class);
        JsonNode s=crear(request); JsonNode repetida=crear(request);
        assertThat(repetida.path("ventaId")).isEqualTo(s.path("ventaId"));
        assertThat(db.queryForObject("SELECT stock_actual FROM producto WHERE nombre='Naranja'",BigDecimal.class)).isEqualByComparingTo(stock.subtract(new BigDecimal("2")));
        mvc.perform(get("/api/public/pagos/"+token(s))).andExpect(status().isOk()).andExpect(jsonPath("$.items[0].nombre").value("Atomic"))
                .andExpect(jsonPath("$.usuario").doesNotExist()).andExpect(header().string("Cache-Control","no-store"));
    }
    @Test void rechazaReutilizarLaSolicitudParaUnPedidoDiferente() throws Exception {
        ObjectNode request=pedido();crear(request);request.put("mesa",2);
        mvc.perform(post("/api/mercadopago/sesiones").header("Authorization",auth).contentType("application/json").content(request.toString()))
                .andExpect(status().isConflict());
    }
    @Test void confirmaYapeUnaSolaVezYSinNuevoDescuento() throws Exception {
        aprobar();JsonNode s=crear(pedido());String token=token(s);ObjectNode p=pago();
        BigDecimal stock=db.queryForObject("SELECT stock_actual FROM producto WHERE nombre='Naranja'",BigDecimal.class);
        for(int i=0;i<2;i++) mvc.perform(post("/api/public/pagos/"+token+"/pagar").contentType("application/json").content(p.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estadoVenta").value("PAGADO"));
        assertThat(db.queryForObject("SELECT COUNT(*) FROM pago WHERE venta_id=?",Integer.class,s.path("ventaId").asLong())).isEqualTo(1);
        assertThat(db.queryForObject("SELECT stock_actual FROM producto WHERE nombre='Naranja'",BigDecimal.class)).isEqualByComparingTo(stock);
        assertThat(db.queryForObject("SELECT solicitud_proveedor FROM intento_pago WHERE idempotency_key=?",String.class,p.path("intentoId").asText())).isNull();
        verify(gateway,times(1)).ejecutar(any());
    }
    @Test void respuestaPerdidaSeReconciliaConElMismoIntento() throws Exception {
        aprobar();JsonNode respuesta=gateway.ejecutar(new CheckoutDTO.Operacion(0L,0L,"dummy",null,"{\"external_reference\":\"dummy\",\"total_amount\":\"1\"}","PROCESANDO"));
        // Conservar el comportamiento de aprobacion pero perder la primera respuesta.
        reset(gateway);
        final int[] llamadas={0};
        when(gateway.ejecutar(any())).thenAnswer(inv->{
            if(llamadas[0]++==0) throw new org.springframework.web.client.ResourceAccessException("timeout simulado");
            CheckoutDTO.Operacion op=inv.getArgument(0);JsonNode req=json.readTree(op.solicitudProveedor());
            ObjectNode order=(ObjectNode)respuesta.deepCopy();order.put("id","ORD-RECUPERADO");order.put("external_reference",req.path("external_reference").asText());
            order.put("total_amount",req.path("total_amount").asText());order.put("total_paid_amount",req.path("total_amount").asText());
            ((ObjectNode)order.path("transactions").path("payments").path(0)).put("paid_amount",req.path("total_amount").asText());return order;
        });
        JsonNode s=crear(pedido());ObjectNode p=pago();
        mvc.perform(post("/api/public/pagos/"+token(s)+"/pagar").contentType("application/json").content(p.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.intento.estado").value("PROCESANDO"));
        mvc.perform(post("/api/public/pagos/"+token(s)+"/sincronizar")).andExpect(status().isOk()).andExpect(jsonPath("$.estadoVenta").value("PAGADO"));
        var captor=org.mockito.ArgumentCaptor.forClass(CheckoutDTO.Operacion.class);verify(gateway,times(2)).ejecutar(captor.capture());
        assertThat(captor.getAllValues().get(0).idempotencyKey()).isEqualTo(captor.getAllValues().get(1).idempotencyKey());
    }
    @Test void impideConfirmarManualConsultarCajaAjenaYAlterarEstado() throws Exception {
        JsonNode s=crear(pedido());
        mvc.perform(get("/api/mercadopago/sesiones/"+s.path("sesionId").asLong()).header("Authorization","Bearer "+jwt.generateToken("11111111","EMPLEADO")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/empleado/ventas/pago").header("Authorization",auth).contentType("application/json")
                .content("{\"ventaId\":"+s.path("ventaId").asLong()+",\"montoPagado\":18.88,\"tipoPago\":\"YAPE\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/admin/ventas/"+s.path("ventaId").asLong()+"/estado").param("nuevoEstado","PAGADO")
                .header("Authorization","Bearer "+jwt.generateToken("12345678","ADMIN"))).andExpect(status().isBadRequest());
    }
    @Test void cancelarDevuelveStockUnaSolaVez() throws Exception {
        BigDecimal stock=db.queryForObject("SELECT stock_actual FROM producto WHERE nombre='Naranja'",BigDecimal.class);JsonNode s=crear(pedido());
        for(int i=0;i<2;i++) mvc.perform(post("/api/mercadopago/sesiones/"+s.path("sesionId").asLong()+"/cancelar").header("Authorization",auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estadoVenta").value("CANCELADO"));
        entities.flush();
        assertThat(db.queryForObject("SELECT stock_actual FROM producto WHERE nombre='Naranja'",BigDecimal.class)).isEqualByComparingTo(stock);
    }
    @Test void tarjetaRechazadaPermiteOtroIntentoEnLaMismaVentaConSusCuotas() throws Exception {
        JsonNode s=crear(pedido());ObjectNode p=pago();p.put("metodo","TARJETA");p.remove("celular");
        p.put("paymentMethodId","master");p.put("paymentTypeId","credit_card");p.put("cuotas",3);
        when(gateway.ejecutar(any())).thenReturn(json.readTree("{\"id\":\"ORD-RECHAZADA\",\"status\":\"failed\"}"));
        mvc.perform(post("/api/public/pagos/"+token(s)+"/pagar").contentType("application/json").content(p.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.intento.estado").value("RECHAZADO"))
                .andExpect(jsonPath("$.estadoVenta").value("PENDIENTE"));
        aprobar();p.put("intentoId",UUID.randomUUID().toString());
        mvc.perform(post("/api/public/pagos/"+token(s)+"/pagar").contentType("application/json").content(p.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estadoVenta").value("PAGADO"));
        var captor=org.mockito.ArgumentCaptor.forClass(CheckoutDTO.Operacion.class);verify(gateway,times(2)).ejecutar(captor.capture());
        assertThat(json.readTree(captor.getValue().solicitudProveedor()).path("transactions").path("payments").path(0)
                .path("payment_method").path("installments").asInt()).isEqualTo(3);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM pago WHERE venta_id=?",Integer.class,s.path("ventaId").asLong())).isEqualTo(1);
    }
    @Test void renovarInvalidaEnlaceAnteriorSinCrearOtraVenta() throws Exception {
        JsonNode s=crear(pedido());
        String renovada=mvc.perform(post("/api/mercadopago/sesiones/"+s.path("sesionId").asLong()+"/renovar").header("Authorization",auth))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ventaId").value(s.path("ventaId").asLong()))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/public/pagos/"+token(s))).andExpect(status().isNotFound());
        mvc.perform(get("/api/public/pagos/"+token(json.readTree(renovada)))).andExpect(status().isOk());
    }
    @Test void intentoInciertoImpideCancelarYCrearOtroCargo() throws Exception {
        when(gateway.ejecutar(any())).thenThrow(new org.springframework.web.client.ResourceAccessException("timeout"));
        JsonNode s=crear(pedido());ObjectNode p=pago();
        mvc.perform(post("/api/public/pagos/"+token(s)+"/pagar").contentType("application/json").content(p.toString())).andExpect(status().isOk());
        p.put("intentoId",UUID.randomUUID().toString());
        mvc.perform(post("/api/public/pagos/"+token(s)+"/pagar").contentType("application/json").content(p.toString())).andExpect(status().isOk());
        mvc.perform(post("/api/mercadopago/sesiones/"+s.path("sesionId").asLong()+"/cancelar").header("Authorization",auth)).andExpect(status().isConflict());
        var captor=org.mockito.ArgumentCaptor.forClass(CheckoutDTO.Operacion.class);verify(gateway,times(2)).ejecutar(captor.capture());
        assertThat(captor.getAllValues().get(0).idempotencyKey()).isEqualTo(captor.getAllValues().get(1).idempotencyKey());
    }
    @Test
    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void cajaYClienteConfirmanSimultaneamenteSinDuplicadosNiErrores() throws Exception {
        // Transacciones reales por peticion y dos EntityManagers de OSIV: ambos leen PENDIENTE
        // antes de que el proveedor responda. La segunda confirmacion debe recargar APROBADO.
        JsonNode s=crear(pedido());long ventaId=s.path("ventaId").asLong();
        java.util.concurrent.ExecutorService workers=java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            when(gateway.ejecutar(any())).thenThrow(new org.springframework.web.client.ResourceAccessException("timeout"));
            mvc.perform(post("/api/public/pagos/"+token(s)+"/pagar").contentType("application/json").content(pago().toString()))
                    .andExpect(status().isOk());
            reset(gateway);
            var barrera=new java.util.concurrent.CyclicBarrier(2);
            when(gateway.ejecutar(any())).thenAnswer(inv->{
                barrera.await(10,java.util.concurrent.TimeUnit.SECONDS);
                return respuestaAprobada(inv.getArgument(0));
            });
            var cliente=workers.submit(()->mvc.perform(post("/api/public/pagos/"+token(s)+"/sincronizar"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.estadoVenta").value("PAGADO")));
            var caja=workers.submit(()->mvc.perform(get("/api/mercadopago/sesiones/"+s.path("sesionId").asLong()).header("Authorization",auth))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.estadoVenta").value("PAGADO")));
            cliente.get(20,java.util.concurrent.TimeUnit.SECONDS);caja.get(20,java.util.concurrent.TimeUnit.SECONDS);
            assertThat(db.queryForObject("SELECT COUNT(*) FROM pago WHERE venta_id=?",Integer.class,ventaId)).isEqualTo(1);
            assertThat(db.queryForObject("SELECT estado FROM intento_pago WHERE sesion_id=?",String.class,s.path("sesionId").asLong())).isEqualTo("APROBADO");
        } finally {
            workers.shutdownNow();workers.awaitTermination(10,java.util.concurrent.TimeUnit.SECONDS);
            // Limpiar exclusivamente la venta creada por esta prueba en la base aislada.
            new org.springframework.transaction.support.TransactionTemplate(transactionManager).executeWithoutResult(status->{
                db.queryForList("SELECT producto_id,SUM(cantidad) AS cantidad FROM movimiento_inventario WHERE tipo_referencia='VENTA' AND referencia_id=? AND tipo_movimiento='SALIDA' GROUP BY producto_id",ventaId)
                        .forEach(row->db.update("UPDATE producto SET stock_actual=stock_actual+?,version=version+1 WHERE id=?",row.get("cantidad"),row.get("producto_id")));
                db.update("DELETE FROM pago WHERE venta_id=?",ventaId);
                db.update("DELETE FROM preparacion_evento WHERE venta_id=?",ventaId);
                db.update("DELETE FROM intento_pago WHERE sesion_id=?",s.path("sesionId").asLong());
                db.update("DELETE FROM sesion_pago WHERE venta_id=?",ventaId);
                db.update("DELETE FROM movimiento_inventario WHERE tipo_referencia='VENTA' AND referencia_id=?",ventaId);
                db.update("DELETE FROM detalle_venta WHERE venta_id=?",ventaId);
                db.update("DELETE FROM venta WHERE id=?",ventaId);
            });
        }
    }
}
