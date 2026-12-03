package com.munaqfit.backend.controller;
import com.munaqfit.backend.service.WebhookService;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
@RestController
public class WebhookController {
    private final WebhookService webhooks;
    public WebhookController(WebhookService webhooks){this.webhooks=webhooks;}
    @PostMapping("/api/mercadopago/webhook") public Map<String,Boolean> recibir(
            @RequestParam(name="data.id",required=false) String id,
            @RequestHeader(name="x-signature",required=false) String firma,
            @RequestHeader(name="x-request-id",required=false) String requestId){
        // El cuerpo no decide estados de pago. La firma valida el id; el trabajador consulta Orders API.
        webhooks.recibir(id,firma,requestId);return Map.of("recibido",true);
    }
}
