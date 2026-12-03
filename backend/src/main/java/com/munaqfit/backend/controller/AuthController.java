package com.munaqfit.backend.controller;

import com.munaqfit.backend.dto.LoginRequest;
import com.munaqfit.backend.dto.LoginResponse;
import com.munaqfit.backend.security.JwtTokenProvider;
import com.munaqfit.backend.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Autenticacion", description = "Login, refresh token y recuperacion de contrasena")
public class AuthController {

    private final AuthService authService;
    private final JwtTokenProvider jwtTokenProvider;
    private final com.munaqfit.backend.service.SesionAuthService sesiones;

    public AuthController(AuthService authService, JwtTokenProvider jwtTokenProvider, com.munaqfit.backend.service.SesionAuthService sesiones) {
        this.authService = authService;
        this.jwtTokenProvider = jwtTokenProvider;
        this.sesiones=sesiones;
    }

    /** Publico: es justamente aqui donde se obtiene el token. */
    @SecurityRequirements
    @Operation(summary = "Inicia sesion y devuelve access + refresh token")
    @ApiResponse(responseCode = "200", description = "Credenciales correctas")
    @ApiResponse(responseCode = "400", description = "Datos invalidos")
    @ApiResponse(responseCode = "401", description = "Credenciales incorrectas o cuenta bloqueada")
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    /**
     * Publico: el refresh token es la credencial. Devuelve un access token
     * nuevo y rota el refresh. El frontend lo llama de forma transparente
     * cuando una peticion responde 401.
     */
    @SecurityRequirements
    @Operation(summary = "Renueva el access token con un refresh token")
    @ApiResponse(responseCode = "200", description = "Token renovado")
    @ApiResponse(responseCode = "401", description = "Refresh token invalido o expirado")
    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refresh(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(authService.refrescarToken(body.get("refreshToken")));
    }

    /** Publico: la respuesta es identica exista o no el correo. */
    @SecurityRequirements
    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(@RequestBody Map<String, String> body) {
        String token = authService.solicitarRecuperacion(body.getOrDefault("email", ""));
        return ResponseEntity.ok(Map.of(
                "message", "Si el correo está registrado, recibirás instrucciones para recuperar tu contraseña",
                "token", token
        ));
    }

    /** Publico: el token de un solo uso llega por correo, no por cabecera. */
    @SecurityRequirements
    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@RequestBody Map<String, String> body) {
        authService.resetPassword(body.getOrDefault("token", ""), body.getOrDefault("newPassword", ""));
        return ResponseEntity.ok(Map.of("message", "Contraseña actualizada exitosamente"));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@RequestHeader(value="Authorization",required=false) String bearer,
            @RequestBody(required=false) Map<String,String> body) {
        sesiones.cerrar(bearer,body==null?null:body.get("refreshToken"));
        return ResponseEntity.ok(Map.of("message", "Sesión cerrada exitosamente"));
    }

    /**
     * Comprueba únicamente si el token JWT recibido es válido.
     * Devuelve 200 si el token es correcto, 401 si falta, está expirado o es inválido.
     * Pensado para que el frontend valide la sesión al cargar la aplicación.
     */
    @GetMapping("/validar-token")
    public ResponseEntity<?> validarToken(
            @RequestHeader(value = "Authorization", required = false) String authorization) {

        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("valido", false, "mensaje", "No se envió el token de autenticación"));
        }

        String token = authorization.substring(7).trim();

        if (!jwtTokenProvider.validateToken(token) || jwtTokenProvider.esRefreshToken(token) || !sesiones.activa(token)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("valido", false, "mensaje", "El token es inválido o ha expirado"));
        }

        Map<String, Object> response = new HashMap<>();
        response.put("valido", true);
        response.put("dni", jwtTokenProvider.getDniFromToken(token));
        response.put("rol", jwtTokenProvider.getRolFromToken(token));
        return ResponseEntity.ok(response);
    }
}
