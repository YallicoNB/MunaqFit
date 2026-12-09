package com.munaqfit.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.munaqfit.backend.dto.PagoRequest;
import com.munaqfit.backend.model.Venta;
import com.munaqfit.backend.repository.*;
import com.munaqfit.backend.security.JwtTokenProvider;
import com.munaqfit.backend.service.PagoService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.assertj.core.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="MP_TEST_DATABASE_URL",matches=".*munaqfit_mp_sandbox_test.*")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
    "spring.config.import=", "spring.datasource.url=${MP_TEST_DATABASE_URL}",
    "spring.jpa.show-sql=false", "app.checkout.mantenimiento=false"})
class CajaConcurrenciaIntegrationTest {
    @Autowired TestRestTemplate http; @Autowired JdbcTemplate db;
    @Autowired JwtTokenProvider jwt; @Autowired PlatformTransactionManager manager;
    @Autowired UsuarioRepository usuarios; @Autowired VentaRepository ventas; @Autowired PagoService pagos;
    @Test void cierreQueEsperaUnCobroIncluyeSuCommitYNoMezclaElTurnoSiguiente()throws Exception {
        var headers=new HttpHeaders();headers.setBearerAuth(jwt.generateToken("87654321","EMPLEADO"));
        String solicitud=UUID.randomUUID().toString();
        var apertura=http.postForEntity("/api/empleado/caja/turnos",new HttpEntity<>(Map.of("solicitudId",solicitud,"efectivoInicial",100),headers),JsonNode.class);
        assertThat(apertura.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        long turno=apertura.getBody().path("id").asLong(); AtomicLong ventaId=new AtomicLong(); AtomicLong siguiente=new AtomicLong();
        var executor=Executors.newSingleThreadExecutor();
        try {
            AtomicReference<Future<ResponseEntity<JsonNode>>> futuro=new AtomicReference<>();
            new TransactionTemplate(manager).execute(status->{
                var empleado=usuarios.findByDni("87654321").orElseThrow();usuarios.bloquearPorId(empleado.getId());
                futuro.set(executor.submit(()->http.postForEntity("/api/empleado/caja/turnos/"+turno+"/cerrar",
                        new HttpEntity<>(Map.of("solicitudId",UUID.randomUUID().toString(),"efectivoContado",118.88),headers),JsonNode.class)));
                // Mientras el cobro mantiene el bloqueo, el cierre no puede finalizar.
                assertThatThrownBy(()->futuro.get().get(300,TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
                var v=new Venta();v.setUsuario(empleado);v.setNumeroPedido("QA-"+UUID.randomUUID().toString().substring(0,20));
                v.setSubtotal(new BigDecimal("16.00"));v.setIgv(new BigDecimal("2.88"));v.setTotal(new BigDecimal("18.88"));
                v=ventas.saveAndFlush(v);ventaId.set(v.getId());
                var pago=new PagoRequest();pago.setVentaId(v.getId());pago.setTipoPago("EFECTIVO");pago.setMontoPagado(new BigDecimal("20.00"));pagos.registrarPago(pago);
                return null;
            });
            var cierre=futuro.get().get(10,TimeUnit.SECONDS);assertThat(cierre.getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(cierre.getBody().path("ventasEfectivo").decimalValue()).isEqualByComparingTo("18.88");
            var nuevo=http.postForEntity("/api/empleado/caja/turnos",new HttpEntity<>(Map.of("solicitudId",UUID.randomUUID().toString(),"efectivoInicial",0),headers),JsonNode.class);
            assertThat(nuevo.getStatusCode()).isEqualTo(HttpStatus.CREATED);siguiente.set(nuevo.getBody().path("id").asLong());
            var actual=http.exchange("/api/empleado/caja/turnos/actual",HttpMethod.GET,new HttpEntity<>(headers),JsonNode.class);
            assertThat(actual.getBody().path("ventasEfectivo").decimalValue()).isEqualByComparingTo("0");
        } finally {
            executor.shutdownNow();
            db.update("DELETE FROM preparacion_evento WHERE venta_id=?",ventaId.get());
            db.update("DELETE FROM pago WHERE venta_id=?",ventaId.get());db.update("DELETE FROM venta WHERE id=?",ventaId.get());
            db.update("DELETE FROM caja_turno WHERE id IN (?,?)",turno,siguiente.get());
        }
    }
}
