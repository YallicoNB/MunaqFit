package com.munaqfit.backend.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "Solicitud publica para evaluar si un carrito requiere coordinacion por pedido grande.")
public record PedidoGrandeEvaluacionRequest(
        @NotEmpty(message = "El pedido debe incluir al menos un detalle")
        @Size(max = 100, message = "El pedido no puede superar 100 lineas")
        @Schema(description = "Lineas del carrito a evaluar (los precios se leen exclusivamente del servidor)")
        List< @Valid DetalleEvaluacion > detalles
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    @Schema(description = "Linea de bebida y cantidad solicitada.")
    public record DetalleEvaluacion(
            @NotNull(message = "El bebidaId es obligatorio")
            @Positive(message = "El bebidaId debe ser positivo")
            @Schema(description = "ID de la bebida en catalogo", example = "1")
            Long bebidaId,

            @NotNull(message = "La cantidad es obligatoria")
            @Min(value = 1, message = "La cantidad debe ser al menos 1")
            @Max(value = 100000, message = "La cantidad supera el maximo evaluable")
            @Schema(description = "Cantidad de unidades", example = "2")
            Integer cantidad
    ) {}
}