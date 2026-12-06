package com.munaqfit.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

@Schema(description = "Solicitud idempotente para abrir un turno de caja.")
public record CajaTurnoAbrirRequest(
        @NotBlank(message = "El solicitudId es obligatorio")
        @Pattern(regexp = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$",
                 message = "El solicitudId debe tener formato UUID valido")
        @Schema(description = "UUID unico de idempotencia generado por el cliente", example = "550e8400-e29b-41d4-a716-446655440000")
        String solicitudId,

        @NotNull(message = "El efectivoInicial es obligatorio")
        @DecimalMin(value = "0.00", message = "El efectivo inicial no puede ser negativo")
        @DecimalMax(value = "1000000.00", message = "El efectivo inicial supera el maximo permitido")
        @Schema(description = "Monto inicial en efectivo en caja (>= 0)", example = "150.00")
        BigDecimal efectivoInicial
) {}