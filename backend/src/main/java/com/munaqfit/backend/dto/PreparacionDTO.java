package com.munaqfit.backend.dto;
import jakarta.validation.constraints.*;
import java.time.LocalDateTime;
import java.util.List;
public final class PreparacionDTO {
    private PreparacionDTO() {}
    public record Cambio(@NotBlank @Pattern(regexp="EN_PREPARACION|LISTO|ENTREGADO") String estado,
            @NotBlank @Pattern(regexp="POR_PREPARAR|EN_PREPARACION|LISTO") String estadoAnterior) {}
    public record Pedido(Long ventaId,String numeroPedido,String tipoVenta,Integer mesa,String estadoPreparacion,
            int preparacionMinutos,LocalDateTime listoEstimadoEn,String contactoNombre,String notas,List<CheckoutDTO.Item> items) {}
}
