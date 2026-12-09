package com.munaqfit.backend;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import java.util.Map;
import static org.assertj.core.api.Assertions.assertThat;

/** Usa Tomcat real: MockMvc no reproduce la redistribucion de sendError a /error. */
@EnabledIfEnvironmentVariable(named="MP_TEST_DATABASE_URL", matches=".*munaqfit_mp_sandbox_test.*")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties={
    "spring.config.import=", "spring.datasource.url=${MP_TEST_DATABASE_URL}",
    "spring.jpa.show-sql=false", "app.checkout.mantenimiento=false"})
class SeguridadHttpIntegrationTest {
    @Autowired TestRestTemplate http;
    String access;
    HttpEntity<?> autorizado() {
        var cabeceras=new HttpHeaders(); cabeceras.setBearerAuth(access);
        return new HttpEntity<>(cabeceras);
    }
    JsonNode login() {
        var r=http.postForEntity("/api/auth/login", Map.of("dni","87654321","password","12345678"), JsonNode.class);
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(r.getBody()).isNotNull();
        access=r.getBody().path("token").asText(); assertThat(access).isNotBlank();
        return r.getBody();
    }
    @AfterEach void cerrarSesion() {
        if(access!=null) http.exchange("/api/auth/logout", HttpMethod.POST, autorizado(), String.class);
    }
    @Test void empleadoAutenticadoRecibe403SinPerderSuSesion() {
        login();
        assertThat(http.exchange("/api/auth/validar-token",HttpMethod.GET,autorizado(),String.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        for(String ruta:new String[]{"/api/admin/usuarios", "/api/productos"}) {
            var r=http.exchange(ruta,HttpMethod.GET,autorizado(),JsonNode.class);
            assertThat(r.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
            assertThat(r.getBody().path("status").asInt()).isEqualTo(403);
            assertThat(r.getBody().path("message").asText()).isEqualTo("Acceso denegado");
        }
        assertThat(http.exchange("/api/auth/validar-token",HttpMethod.GET,autorizado(),String.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(http.getForEntity("/api/admin/usuarios",String.class).getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
    @Test void logoutRevocaAccessYRefreshEnPeticionesHttpReales() {
        JsonNode tokens=login();
        assertThat(http.exchange("/api/auth/logout",HttpMethod.POST,autorizado(),String.class)
                .getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(http.exchange("/api/empleado/ordenes/historial",HttpMethod.GET,autorizado(),String.class)
                .getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(http.postForEntity("/api/auth/refresh",Map.of("refreshToken",tokens.path("refreshToken").asText()),String.class)
                .getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
