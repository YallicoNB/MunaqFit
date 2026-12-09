package com.munaqfit.backend.service;

import com.munaqfit.backend.model.Parametro;
import com.munaqfit.backend.repository.ParametroRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
@RequiredArgsConstructor
public class IgvService {

    public static final String CODIGO_PARAMETRO_IGV = "IGV";
    private static final BigDecimal TASA_RESPALDO = new BigDecimal("0.18");

    private final ParametroRepository parametroRepository;

    /**
     * Lee parametro.codigo = 'IGV' como fraccion decimal (ej. 0.18).
     * Si el parametro no existe o contiene un valor no numerico/negativo,
     * usa el respaldo para evitar caidas en el calculo de ventas.
     */
    @Transactional(readOnly = true)
    public BigDecimal obtenerTasaIgv() {
        return parametroRepository.findByCodigo(CODIGO_PARAMETRO_IGV)
                .map(Parametro::getValor)
                .map(this::interpretarTasa)
                .orElse(TASA_RESPALDO);
    }

    public BigDecimal calcularIgv(BigDecimal subtotal) {
        BigDecimal base = (subtotal != null ? subtotal : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        return base.multiply(obtenerTasaIgv()).setScale(2, RoundingMode.HALF_UP);
    }

    public BigDecimal calcularTotal(BigDecimal subtotal) {
        BigDecimal base = (subtotal != null ? subtotal : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        return base.add(calcularIgv(base)).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal interpretarTasa(String valor) {
        if (valor == null || valor.isBlank()) {
            return TASA_RESPALDO;
        }
        try {
            BigDecimal tasa = new BigDecimal(valor.trim());
            if (tasa.compareTo(BigDecimal.ZERO) < 0 || tasa.compareTo(BigDecimal.ONE) >= 0) {
                return TASA_RESPALDO;
            }
            return tasa;
        } catch (NumberFormatException ex) {
            return TASA_RESPALDO;
        }
    }
}