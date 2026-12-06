package com.munaqfit.backend.controller;

import com.munaqfit.backend.dto.CajaTurnoAbrirRequest;
import com.munaqfit.backend.dto.CajaTurnoCerrarRequest;
import com.munaqfit.backend.dto.CajaTurnoDTO;
import com.munaqfit.backend.dto.PageResponse;
import com.munaqfit.backend.service.CajaTurnoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@Tag(name = "Caja - Turnos", description = "Apertura, consulta, arqueo de cierre e historial de turnos de caja")
public class CajaTurnoController {

    private final CajaTurnoService cajaTurnoService;

    @Operation(summary = "Abre un turno de caja para el empleado autenticado (idempotente por solicitudId)")
    @PostMapping("/api/empleado/caja/turnos")
    @PreAuthorize("hasAnyRole('ADMIN','EMPLEADO')")
    public ResponseEntity< CajaTurnoDTO > abrirTurno(@Valid @RequestBody CajaTurnoAbrirRequest request,
                                                     Authentication authentication) {
        var resultado = cajaTurnoService.abrirTurno(request, authentication.getName());
        return resultado.creado()
                ? ResponseEntity.status(HttpStatus.CREATED).body(resultado.turno())
                : ResponseEntity.ok(resultado.turno());
    }

    @Operation(summary = "Obtiene el turno de caja abierto del empleado autenticado o 204 si no tiene uno")
    @GetMapping("/api/empleado/caja/turnos/actual")
    @PreAuthorize("hasAnyRole('ADMIN','EMPLEADO')")
    public ResponseEntity< CajaTurnoDTO > obtenerTurnoActual(Authentication authentication) {
        return cajaTurnoService.obtenerTurnoActual(authentication.getName())
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @Operation(summary = "Cierra un turno de caja calculando efectivo esperado y diferencia de forma inmutable")
    @PostMapping("/api/empleado/caja/turnos/{id}/cerrar")
    @PreAuthorize("hasAnyRole('ADMIN','EMPLEADO')")
    public ResponseEntity< CajaTurnoDTO > cerrarTurno(@PathVariable Long id,
                                                      @Valid @RequestBody CajaTurnoCerrarRequest request,
                                                      Authentication authentication) {
        return ResponseEntity.ok(cajaTurnoService.cerrarTurno(id, request, authentication.getName()));
    }

    @Operation(summary = "Lista turnos de caja paginados con filtros por rango de fechas y usuario (ADMIN)")
    @GetMapping("/api/admin/caja/turnos")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity< PageResponse< CajaTurnoDTO > > listarTurnosAdmin(
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamano,
            @RequestParam(required = false) String desde,
            @RequestParam(required = false) String hasta,
            @RequestParam(required = false) Long usuarioId,
            @RequestParam(defaultValue = "abiertoEn,desc") String orden) {
        return ResponseEntity.ok(cajaTurnoService.listarTurnosAdmin(pagina, tamano, desde, hasta, usuarioId, orden));
    }
}