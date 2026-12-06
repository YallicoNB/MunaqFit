package com.munaqfit.backend.controller;

import com.munaqfit.backend.dto.PedidoGrandeEvaluacionRequest;
import com.munaqfit.backend.dto.PedidoGrandeEvaluacionResponse;
import com.munaqfit.backend.service.PedidoGrandeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public/tienda")
@RequiredArgsConstructor
@Tag(name = "Tienda Publica - Evaluacion", description = "Evaluacion preventiva de pedidos grandes segun umbrales configurados")
public class PedidoGrandeController {

    private final PedidoGrandeService pedidoGrandeService;

    @Operation(summary = "Evalua si un pedido alcanza o supera los umbrales de cantidad o monto total")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Resultado de evaluacion (requiereCoordinacion, mensaje, contactoUrl, cantidadTotal)"),
            @ApiResponse(responseCode = "400", description = "Detalles vacios, cantidades invalidas o bebida inactiva"),
            @ApiResponse(responseCode = "404", description = "Alguna bebida solicitada no existe")
    })
    @PostMapping("/evaluacion")
    public ResponseEntity< PedidoGrandeEvaluacionResponse > evaluarPedido(
            @Valid @RequestBody PedidoGrandeEvaluacionRequest request) {
        return ResponseEntity.ok(pedidoGrandeService.evaluar(request));
    }
}