package com.munaqfit.backend.service;
import com.munaqfit.backend.config.MercadoPagoConfig;
import com.munaqfit.backend.exception.CustomExceptions.*;
import com.munaqfit.backend.model.WebhookBuzon;
import com.munaqfit.backend.repository.WebhookBuzonRepository;
import org.springframework.stereotype.Service;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.*;

@Service
public class WebhookService {
    private static final org.slf4j.Logger log=org.slf4j.LoggerFactory.getLogger(WebhookService.class);
    private UnauthorizedException rechazar(String motivo){
        // Solo categorias fijas: nunca firmas, credenciales, payloads ni datos personales.
        log.warn("Webhook sandbox rechazado: {}",motivo);
        return new UnauthorizedException("Firma de webhook invalida");
    }
    private final MercadoPagoConfig config;private final WebhookBuzonRepository buzon;
    public WebhookService(MercadoPagoConfig config,WebhookBuzonRepository buzon){this.config=config;this.buzon=buzon;}
    public void recibir(String id,String firma,String requestId){
        if(config.getWebhookSecret().isBlank())throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"Webhook sandbox pendiente de configurar");
        if(id==null)throw rechazar("DATA_ID_AUSENTE");
        if(!id.matches("ORD[A-Za-z0-9-]{1,60}"))throw rechazar("DATA_ID_FORMATO");
        if(requestId==null)throw rechazar("REQUEST_ID_AUSENTE");
        if(!requestId.matches("[A-Za-z0-9-]{1,100}"))throw rechazar("REQUEST_ID_FORMATO");
        if(firma==null)throw rechazar("FIRMA_AUSENTE");
        if(firma.length()>300)throw rechazar("FIRMA_LONGITUD");
        try {
            Map<String,String> campos=new HashMap<>();for(String c:firma.split(",")){String[] p=c.trim().split("=",2);if(p.length==2&&campos.put(p[0],p[1])!=null)throw new IllegalArgumentException();}
            String ts=campos.get("ts"),v1=campos.get("v1");if(ts==null||!ts.matches("[0-9]{10,13}")||v1==null||!v1.matches("[a-fA-F0-9]{64}"))throw new IllegalArgumentException();
            long epoch=Long.parseLong(ts);if(ts.length()>10)epoch/=1000;
            if(Math.abs(Instant.now().getEpochSecond()-epoch)>600)throw rechazar("TIMESTAMP_FUERA_DE_VENTANA");
            Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(config.getWebhookSecret().getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
            // El SDK oficial conserva data.id; los eventos automaticos tambien pueden
            // firmar su forma en minusculas. Ambas variantes autentican el mismo recurso.
            // Se calculan y comparan las dos siempre, sin aceptar payloads sin firma.
            String sufijo=";request-id:"+requestId+";ts:"+ts+";";
            byte[] recibida=HexFormat.of().parseHex(v1);
            boolean original=MessageDigest.isEqual(mac.doFinal(("id:"+id+sufijo).getBytes(StandardCharsets.UTF_8)),recibida);
            boolean normalizada=MessageDigest.isEqual(mac.doFinal(("id:"+id.toLowerCase(Locale.ROOT)+sufijo).getBytes(StandardCharsets.UTF_8)),recibida);
            if(!(original|normalizada))throw rechazar("HMAC_NO_COINCIDE");
            String clave=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((id+":"+requestId+":"+ts).getBytes(StandardCharsets.UTF_8)));
            if(!buzon.existsById(clave)){var e=new WebhookBuzon();e.setId(clave);e.setOrderId(id);
                try{buzon.saveAndFlush(e);}catch(org.springframework.dao.DataIntegrityViolationException repetida){if(!buzon.existsById(clave))throw repetida;}}
            log.info("Webhook sandbox autenticado y recibido; manifest={}",original?"ORIGINAL":"MINUSCULAS");
        }catch(UnauthorizedException e){throw e;}catch(GeneralSecurityException|IllegalArgumentException e){throw rechazar("FIRMA_FORMATO_O_CRIPTOGRAFIA");}
    }
}
