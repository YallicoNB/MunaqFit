package com.munaqfit.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Resultado de la evaluacion de pedido grande.")
public record PedidoGrandeEvaluacionResponse(
        @Schema(description = "Indica si el pedido alcanza o supera algun umbral configurado", example = "false")
        boolean requiereCoordinacion,

        @Schema(description = "Mensaje informativo cuando requiereCoordinacion es true; null en caso contrario")
        String mensaje,

        @Schema(description = "URL de contacto configurada en CONTACTO_PEDIDOS_URL; null si no aplica")
        String contactoUrl,

        @Schema(description = "Suma total de unidades evaluadas en el pedido", example = "2")
        int cantidadTotal
) {}