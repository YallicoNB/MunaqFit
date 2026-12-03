package com.munaqfit.backend.dto;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
public final class ClienteDTO {
    private ClienteDTO() {}
    public record Registro(@NotBlank @Size(max=100) String nombre,
            @NotBlank @Pattern(regexp="9[0-9]{8}") String celular,
            @NotBlank @Email @Size(max=100) String email,
            @NotBlank @Size(min=8,max=72) String password,
            @Past LocalDate fechaNacimiento) {}
    public record Login(@NotBlank @Email @Size(max=100) String email,@NotBlank @Size(max=72) String password) {}
    public record Perfil(Long id,String nombre,String celular,String email,LocalDate fechaNacimiento) {}
    public record Sesion(String token,String refreshToken,String rol,Perfil cliente) {}
}
