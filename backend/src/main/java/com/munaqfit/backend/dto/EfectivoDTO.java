package com.munaqfit.backend.dto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
public record EfectivoDTO(@NotNull @Valid CheckoutDTO.Crear pedido,
        @NotNull @DecimalMin("0.00") @DecimalMax("100000.00") BigDecimal montoRecibido) {}
