package com.munaqfit.backend.service;

import com.munaqfit.backend.model.Parametro;
import com.munaqfit.backend.repository.ParametroRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IgvServiceTest {

    @Mock
    private ParametroRepository parametroRepository;

    private IgvService igvService;

    @BeforeEach
    void setUp() {
        igvService = new IgvService(parametroRepository);
    }

    @Test
    void leeTasaDesdeParametroYReflejaCambiosDinamicos() {
        Parametro p18 = new Parametro();
        p18.setCodigo("IGV");
        p18.setValor("0.18");
        when(parametroRepository.findByCodigo("IGV")).thenReturn(Optional.of(p18));

        assertThat(igvService.obtenerTasaIgv()).isEqualByComparingTo("0.18");
        assertThat(igvService.calcularIgv(new BigDecimal("100.00"))).isEqualByComparingTo("18.00");
        assertThat(igvService.calcularTotal(new BigDecimal("100.00"))).isEqualByComparingTo("118.00");

        Parametro p10 = new Parametro();
        p10.setCodigo("IGV");
        p10.setValor("0.10");
        when(parametroRepository.findByCodigo("IGV")).thenReturn(Optional.of(p10));

        assertThat(igvService.obtenerTasaIgv()).isEqualByComparingTo("0.10");
        assertThat(igvService.calcularIgv(new BigDecimal("100.00"))).isEqualByComparingTo("10.00");
        assertThat(igvService.calcularTotal(new BigDecimal("100.00"))).isEqualByComparingTo("110.00");
    }

    @Test
    void usaRespaldoSiParametroNoExisteOEsInvalido() {
        when(parametroRepository.findByCodigo("IGV")).thenReturn(Optional.empty());
        assertThat(igvService.obtenerTasaIgv()).isEqualByComparingTo("0.18");

        Parametro invalido = new Parametro();
        invalido.setCodigo("IGV");
        invalido.setValor("-0.05");
        when(parametroRepository.findByCodigo("IGV")).thenReturn(Optional.of(invalido));
        assertThat(igvService.obtenerTasaIgv()).isEqualByComparingTo("0.18");
    }
}