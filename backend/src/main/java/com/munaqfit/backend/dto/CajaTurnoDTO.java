package com.munaqfit.backend.dto;

import com.munaqfit.backend.model.CajaTurno;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Schema(description = "Estado e instantanea contable de un turno de caja.")
public record CajaTurnoDTO(
        Long id,
        Long usuarioId,
        String usuarioNombre,
        String usuarioDni,
        String estado,
        LocalDateTime abiertoEn,
        LocalDateTime cerradoEn,
        BigDecimal efectivoInicial,
        BigDecimal ventasEfectivo,
        BigDecimal efectivoEsperado,
        BigDecimal efectivoContado,
        BigDecimal diferencia,
        String observacion
) {
    public static CajaTurnoDTO desdeCerrado(CajaTurno t) {
        return new CajaTurnoDTO(
                t.getId(),
                t.getUsuario() != null ? t.getUsuario().getId() : null,
                t.getUsuario() != null ? t.getUsuario().getNombreCompleto() : null,
                t.getUsuario() != null ? t.getUsuario().getDni() : null,
                t.getEstado() != null ? t.getEstado().name() : null,
                t.getAbiertoEn(),
                t.getCerradoEn(),
                t.getEfectivoInicial(),
                t.getVentasEfectivo(),
                t.getEfectivoEsperado(),
                t.getEfectivoContado(),
                t.getDiferencia(),
                t.getObservacion()
        );
    }

    public static CajaTurnoDTO desdeAbierto(CajaTurno t, BigDecimal ventasEfectivoActuales) {
        BigDecimal ventas = ventasEfectivoActuales != null ? ventasEfectivoActuales : BigDecimal.ZERO;
        BigDecimal esperado = t.getEfectivoInicial().add(ventas);
        return new CajaTurnoDTO(
                t.getId(),
                t.getUsuario() != null ? t.getUsuario().getId() : null,
                t.getUsuario() != null ? t.getUsuario().getNombreCompleto() : null,
                t.getUsuario() != null ? t.getUsuario().getDni() : null,
                t.getEstado() != null ? t.getEstado().name() : null,
                t.getAbiertoEn(),
                null,
                t.getEfectivoInicial(),
                ventas,
                esperado,
                null,
                null,
                t.getObservacion()
        );
    }
}