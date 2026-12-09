package com.munaqfit.backend.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "Datos historicos de un ticket interno de venta pagada.")
public record TicketDTO(
        @Schema(description = "ID interno de la venta", example = "42")
        Long ventaId,

        @Schema(description = "Numero correlativo legible del pedido", example = "PED-20261205-0007")
        String numeroPedido,

        @Schema(description = "Fecha y hora en que se completo el pago")
        LocalDateTime fechaPago,

        @Schema(description = "Indica si el comprobante corresponde a entorno sandbox/demostracion", example = "true")
        boolean sandbox,

        @Schema(description = "Metodo con el que se pago la venta", example = "EFECTIVO")
        String tipoPago,

        @Schema(description = "Numero de operacion del pago digital o null si fue efectivo", example = "MP-987654321")
        String numeroOperacion,

        @Schema(description = "Detalle historico de bebidas vendidas")
        List< ItemTicketDTO > items,

        @Schema(description = "Subtotal historico antes de IGV", example = "32.00")
        BigDecimal subtotal,

        @Schema(description = "Tasa de IGV aplicada al momento de la venta", example = "0.1800")
        BigDecimal igvTasa,

        @Schema(description = "Monto de IGV cobrado en la venta", example = "5.76")
        BigDecimal igv,

        @Schema(description = "Total final pagado", example = "37.76")
        BigDecimal total,
        BigDecimal descuento
) {
    @Schema(description = "Linea de detalle del ticket con precios historicos congelados.")
    public record ItemTicketDTO(
            String nombre,
            Integer cantidad,
            BigDecimal precioUnitario,
            BigDecimal subtotal
    ) {}
}