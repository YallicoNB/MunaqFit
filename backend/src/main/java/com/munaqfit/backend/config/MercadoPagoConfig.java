package com.munaqfit.backend.config;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Exclusivamente credenciales del entorno Prueba. No existe modo de cobro real. */
@Getter
@Component
public class MercadoPagoConfig {
    @Value("${app.mercadopago.public-key:}") private String publicKey;
    @Value("${app.mercadopago.access-token:}") private String accessToken;
    @Value("${app.mercadopago.frontend-url:http://localhost:4200}") private String frontendUrl;
    @Value("${app.mercadopago.session-minutes:120}") private int sessionMinutes;
    @Value("${app.mercadopago.webhook-secret:}") private String webhookSecret;

    public boolean configurado() {
        return publicKey != null && !publicKey.isBlank() && accessToken != null && !accessToken.isBlank();
    }
    public void exigirConfiguracion() {
        if (!configurado()) throw new IllegalStateException("Configura las credenciales de PRUEBA de Mercado Pago en el servidor.");
    }
}
