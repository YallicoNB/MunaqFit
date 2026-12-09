package com.munaqfit.backend.dto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.List;
import com.munaqfit.backend.dto.CheckoutDTO.Linea;
public final class TiendaDTO {
    private TiendaDTO() {}
    public record Pedido(@NotBlank @Pattern(regexp="[a-fA-F0-9-]{36}") String solicitudId,
            @NotBlank @Size(max=100) String nombre,
            @NotBlank @Pattern(regexp="9[0-9]{8}") String celular,
            @Email @Size(max=100) String email,
            @Size(max=255) String notas,
            @NotEmpty @Size(max=30) List<@Valid Linea> detalles,
            @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
            @Size(max=30) String terminosVersion,
            @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
            Boolean aceptaTerminos) {
        public Pedido(String solicitudId,String nombre,String celular,String email,String notas,List<Linea> detalles) {
            this(solicitudId,nombre,celular,email,notas,detalles,null,null);
        }
    }
    public record BebidaPublica(Long id,String nombre,String descripcion,BigDecimal precio,String imagenUrl,
            String categoria,boolean disponible,int cantidadDisponible) {}
    public record Configuracion(int preparacionMinutos,BigDecimal igvTasa,String zonaHoraria,boolean sandbox) {}
    public record Tiempo(@Min(1) @Max(180) int minutos) {}
}
