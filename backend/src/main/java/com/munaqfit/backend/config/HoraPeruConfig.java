package com.munaqfit.backend.config;
import jakarta.annotation.PostConstruct;
import org.springframework.context.annotation.Configuration;
import java.util.TimeZone;
/** Las fechas locales de negocio se crean en Lima tanto en local como en Render. */
@Configuration
public class HoraPeruConfig {
    @PostConstruct void configurar(){TimeZone.setDefault(TimeZone.getTimeZone("America/Lima"));}
}
