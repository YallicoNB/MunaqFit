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
    private final MercadoPagoConfig config;private final WebhookBuzonRepository buzon;
    public WebhookService(MercadoPagoConfig config,WebhookBuzonRepository buzon){this.config=config;this.buzon=buzon;}
    public void recibir(String id,String firma,String requestId){
        if(config.getWebhookSecret().isBlank())throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,"Webhook sandbox pendiente de configurar");
        if(id==null||!id.matches("ORD[A-Za-z0-9-]{1,60}")||requestId==null||!requestId.matches("[A-Za-z0-9-]{1,100}")||firma==null||firma.length()>300)
            throw new UnauthorizedException("Firma de webhook invalida");
        try {
            Map<String,String> campos=new HashMap<>();for(String c:firma.split(",")){String[] p=c.trim().split("=",2);if(p.length==2&&campos.put(p[0],p[1])!=null)throw new IllegalArgumentException();}
            String ts=campos.get("ts"),v1=campos.get("v1");if(ts==null||!ts.matches("[0-9]{10,13}")||v1==null||!v1.matches("[a-fA-F0-9]{64}"))throw new IllegalArgumentException();
            long epoch=Long.parseLong(ts);if(ts.length()>10)epoch/=1000;
            if(Math.abs(Instant.now().getEpochSecond()-epoch)>600)throw new IllegalArgumentException();
            String manifest="id:"+id.toLowerCase(Locale.ROOT)+";request-id:"+requestId+";ts:"+ts+";";
            Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(config.getWebhookSecret().getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
            if(!MessageDigest.isEqual(mac.doFinal(manifest.getBytes(StandardCharsets.UTF_8)),HexFormat.of().parseHex(v1)))throw new IllegalArgumentException();
            String clave=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest((id+":"+requestId+":"+ts).getBytes(StandardCharsets.UTF_8)));
            if(!buzon.existsById(clave)){var e=new WebhookBuzon();e.setId(clave);e.setOrderId(id);
                try{buzon.saveAndFlush(e);}catch(org.springframework.dao.DataIntegrityViolationException repetida){if(!buzon.existsById(clave))throw repetida;}}
        }catch(UnauthorizedException e){throw e;}catch(GeneralSecurityException|IllegalArgumentException e){throw new UnauthorizedException("Firma de webhook invalida");}
    }
}
