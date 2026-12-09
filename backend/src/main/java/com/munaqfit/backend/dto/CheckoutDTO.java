package com.munaqfit.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class CheckoutDTO {
    private CheckoutDTO() {}
    public record Linea(@NotNull @Positive Long bebidaId, @NotNull @Min(1) @Max(100) Integer cantidad) {}
    public record Crear(
            @NotBlank @Pattern(regexp="[a-fA-F0-9-]{36}") String solicitudId,
            @Min(1) @Max(100) Integer mesa,
            @NotBlank @Pattern(regexp="LOCAL|RECOJO") String tipoVenta,
            @Size(max=255) String notas,
            @NotEmpty @Size(max=100) List<@Valid Linea> detalles) {}
    public record Pagar(
            @NotBlank @Pattern(regexp="[a-fA-F0-9-]{36}") String intentoId,
            @NotBlank @Pattern(regexp="YAPE|TARJETA") String metodo,
            @NotBlank @Size(max=200) String token,
            @NotBlank @Email @Size(max=100) String email,
            @Pattern(regexp="11111111[1-8]") String celular,
            @Pattern(regexp="visa|master|amex|diners") String paymentMethodId,
            @Pattern(regexp="credit_card|debit_card") String paymentTypeId,
            @Pattern(regexp="DNI|CE") String documentoTipo,
            @Pattern(regexp="[0-9]{8,12}") String documentoNumero,
            @Min(1) @Max(24) Integer cuotas) {}
    public record Item(String nombre, int cantidad, BigDecimal subtotal) {}
    public record Sesion(Long sesionId, Long ventaId, String numeroPedido, String estadoVenta, BigDecimal total,
            LocalDateTime expiraEn, boolean expirada, String urlPago, String publicKey,
            boolean sandbox, List<Item> items, Intento intento,
            String tipoVenta,String origen,String estadoPreparacion,int preparacionMinutos,LocalDateTime listoEstimadoEn, BigDecimal descuento, String beneficioCodigo) {}
    public record Intento(String intentoId, String estado, String mensaje, String proveedorId) {}
    public record Operacion(Long sesionId, Long intentoDbId, String idempotencyKey, String proveedorId,
            String solicitudProveedor, String estado) {}
}
