package com.munaqfit.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import static org.assertj.core.api.Assertions.*;

class StagingConfigTest {
    private StagingConfig config(String db,String front){
        var c=new StagingConfig();ReflectionTestUtils.setField(c,"base",db);ReflectionTestUtils.setField(c,"frontend",front);return c;
    }
    @Test void rechazaBaseDeProduccion(){
        assertThatThrownBy(()->config("jdbc:mysql://example.test:4000/munaqfit?sslMode=VERIFY_IDENTITY","https://munaqfit-staging.example.com").verificar())
                .isInstanceOf(IllegalStateException.class);
    }
    @Test void rechazaFrontendDeProduccion(){
        assertThatThrownBy(()->config("jdbc:mysql://example.test:4000/munaqfit_staging","https://munaq-fit-rho.vercel.app").verificar())
                .isInstanceOf(IllegalStateException.class);
    }
    @Test void aceptaEntornoIndependiente(){
        assertThatCode(()->config("jdbc:mysql://example.test:4000/munaqfit_staging?sslMode=VERIFY_IDENTITY","https://munaqfit-staging.example.com").verificar()).doesNotThrowAnyException();
    }
}
