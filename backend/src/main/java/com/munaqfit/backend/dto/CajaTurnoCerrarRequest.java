package com.munaqfit.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(description = "Solicitud idempotente para cerrar un turno de caja con arqueo.")
public record CajaTurnoCerrarRequest(
        @NotBlank(message = "El solicitudId es obligatorio")
        @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
                 message = "El solicitudId debe tener formato UUID valido")
        @Schema(description = "UUID unico de idempotencia para el cierre", example = "660e8400-e29b-41d4-a716-446655440001")
        String solicitudId,

        @NotNull(message = "El efectivoContado es obligatorio")
        @DecimalMin(value = "0.00", message = "El efectivo contado no puede ser negativo")
        @DecimalMax(value = "1000000.00", message = "El efectivo contado supera el maximo permitido")
        @Schema(description = "Efectivo fisico contado al cierre (>= 0)", example = "420.50")
        BigDecimal efectivoContado,

        @Size(max = 255, message = "La observacion no puede superar 255 caracteres")
        @Schema(description = "Observacion opcional del arqueo (maximo 255 caracteres)")
        String observacion
) {}