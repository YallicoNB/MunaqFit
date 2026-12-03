package com.munaqfit.backend.config;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import java.net.URI;
@Configuration @Profile("staging")
public class StagingConfig {
    @Value("${spring.datasource.url}") private String base;
    @Value("${app.mercadopago.frontend-url}") private String frontend;
    @PostConstruct void verificar(){
        if(!base.matches("jdbc:mysql://[^/]+/munaqfit_staging(?:\\?.*)?"))
            throw new IllegalStateException("Staging requiere la base independiente munaqfit_staging.");
        URI url=URI.create(frontend);
        if(!"https".equals(url.getScheme())||url.getHost()==null||"munaq-fit-rho.vercel.app".equals(url.getHost()))
            throw new IllegalStateException("Staging requiere un frontend HTTPS independiente.");
    }
}
