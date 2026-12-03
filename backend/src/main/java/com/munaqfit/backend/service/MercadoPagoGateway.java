package com.munaqfit.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.munaqfit.backend.config.MercadoPagoConfig;
import com.munaqfit.backend.dto.CheckoutDTO;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Map;

/** Orders API real con credenciales de PRUEBA; nunca inventa una aprobacion. */
@Service
public class MercadoPagoGateway {
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(MercadoPagoGateway.class);
    private final MercadoPagoConfig config;
    private final ObjectMapper json;
    private final RestClient client;

    @org.springframework.beans.factory.annotation.Autowired
    public MercadoPagoGateway(MercadoPagoConfig config, ObjectMapper json) {
        this(config, json, crearCliente());
    }
    MercadoPagoGateway(MercadoPagoConfig config, ObjectMapper json, RestClient client) {
        this.config = config; this.json = json; this.client = client;
    }
    private static RestClient crearCliente() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(8000); factory.setReadTimeout(20000);
        return RestClient.builder().baseUrl("https://api.mercadopago.com").requestFactory(factory).build();
    }

    public void validarTokenPrueba(CheckoutDTO.Pagar datos) {
        config.exigirConfiguracion();
        if ("YAPE".equals(datos.metodo())) {
            if (datos.celular() == null || !datos.celular().matches("11111111[1-8]"))
                throw new IllegalArgumentException("Solo se admiten celulares ficticios de Yape (111111111 a 111111118).");
            return;
        }
        if (datos.paymentMethodId() == null || datos.paymentTypeId() == null)
            throw new IllegalArgumentException("Faltan los datos tokenizados de la tarjeta de prueba.");
        // Rechazar tarjetas reales ANTES de crear una order, incluso si se configurara una llave equivocada.
        JsonNode token = client.get().uri("/v1/card_tokens/{id}?public_key={key}", datos.token(), config.getPublicKey())
                .retrieve().body(JsonNode.class);
        String tarjeta = token == null ? "" : token.path("first_six_digits").asText() + ":" + token.path("last_four_digits").asText();
        if (!Map.of("503175:0604", "master", "450995:3704", "visa").getOrDefault(tarjeta, "").equals(datos.paymentMethodId()))
            throw new IllegalArgumentException("Solo se admiten las tarjetas ficticias indicadas en esta pagina de sandbox.");
    }

    public JsonNode ejecutar(CheckoutDTO.Operacion op) {
        config.exigirConfiguracion();
        if (op.proveedorId() != null) {
            return client.get().uri("/v1/orders/{id}", op.proveedorId())
                    .header("Authorization", "Bearer " + config.getAccessToken()).retrieve().body(JsonNode.class);
        }
        return client.post().uri("/v1/orders").contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + config.getAccessToken())
                .header("X-Idempotency-Key", op.idempotencyKey()).body(op.solicitudProveedor())
                .exchange((request, response) -> {
                    JsonNode body = json.readTree(response.getBody());
                    if (response.getStatusCode().is2xxSuccessful() || (body != null && body.path("id").asText().startsWith("ORD"))) return body;
                    int status = response.getStatusCode().value();
                    // Solo codigos de diagnostico: nunca el cuerpo con tokens o datos del pagador.
                    log.warn("Mercado Pago sandbox: HTTP {}, codigo {}, detalle {}", status,
                            body == null ? "" : body.path("error").asText(),
                            body == null ? "" : body.path("errors").path(0).path("code").asText());
                    if (status == 400 || status == 401 || status == 403 || status == 402 || status == 422) {
                        throw new Rechazo(status == 401 || status == 403
                                ? "Mercado Pago no autorizo las credenciales de prueba. Revisa la configuracion."
                                : "Mercado Pago rechazo el intento. Comprueba los datos ficticios y vuelve a intentar.");
                    }
                    // Timeout, 409, 429 o 5xx: resultado incierto. Repetir con MISMO cuerpo y clave, nunca otro cargo.
                    throw new IOException("Respuesta temporal del proveedor");
                });
    }
    public JsonNode consultarOrder(String id) {
        config.exigirConfiguracion();
        return client.get().uri("/v1/orders/{id}",id).header("Authorization","Bearer "+config.getAccessToken())
                .retrieve().body(JsonNode.class);
    }

    public static boolean aprobada(JsonNode order, BigDecimal total, String referencia, String metodo) {
        if (order == null || order.path("live_mode").asBoolean(false)) return false;
        JsonNode pago = order.path("transactions").path("payments").path(0);
        try {
            return order.path("id").asText().startsWith("ORD")
                    && referencia.equals(order.path("external_reference").asText())
                    && "processed".equals(order.path("status").asText())
                    && "accredited".equals(order.path("status_detail").asText())
                    && "processed".equals(pago.path("status").asText())
                    && "accredited".equals(pago.path("status_detail").asText())
                    && total.compareTo(new BigDecimal(order.path("total_amount").asText())) == 0
                    && total.compareTo(new BigDecimal(order.path("total_paid_amount").asText())) == 0
                    && total.compareTo(new BigDecimal(pago.path("paid_amount").asText())) == 0
                    && "PEN".equals(order.path("currency").asText(order.path("currency_id").asText("PEN")))
                    && ("YAPE".equals(metodo) ? "yape".equals(pago.path("payment_method").path("id").asText())
                       : java.util.Set.of("visa", "master").contains(pago.path("payment_method").path("id").asText()));
        } catch (NumberFormatException ex) { return false; }
    }
    public static class Rechazo extends RuntimeException {
        public Rechazo(String message) { super(message); }
    }
}
