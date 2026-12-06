package com.munaqfit.backend.controller.Admin;

import com.munaqfit.backend.dto.CambiarRolRequest;
import com.munaqfit.backend.dto.PageResponse;
import com.munaqfit.backend.dto.UsuarioCreateRequest;
import com.munaqfit.backend.dto.UsuarioDTO;
import com.munaqfit.backend.dto.UsuarioUpdateRequest;
import com.munaqfit.backend.service.AdminUsuarioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/usuarios")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "Admin - Usuarios", description = "Gestion de empleados, edicion de datos basicos y cambio de roles")
public class AdminUsuarioController {

    private final AdminUsuarioService adminUsuarioService;

    @Operation(summary = "Lista usuarios paginados con busqueda por DNI/nombre y filtro por estado")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Listado paginado obtenido"),
            @ApiResponse(responseCode = "403", description = "Acceso exclusivo para ADMIN")
    })
    @GetMapping
    public ResponseEntity< PageResponse< UsuarioDTO > > listarUsuarios(
            @RequestParam(defaultValue = "0") int pagina,
            @RequestParam(defaultValue = "20") int tamano,
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) String estado,
            @RequestParam(defaultValue = "fechaCreacion,desc") String orden) {
        return ResponseEntity.ok(adminUsuarioService.listarUsuarios(pagina, tamano, busqueda, estado, orden));
    }

    @Operation(summary = "Crea un empleado (rol EMPLEADO, estado ACTIVO)")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Empleado creado"),
            @ApiResponse(responseCode = "400", description = "Datos invalidos"),
            @ApiResponse(responseCode = "409", description = "DNI o correo duplicado")
    })
    @PostMapping
    public ResponseEntity< UsuarioDTO > crearEmpleado(@Valid @RequestBody UsuarioCreateRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminUsuarioService.crearEmpleado(request));
    }

    @Operation(summary = "Inactiva (soft delete) a un empleado")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Empleado inactivado"),
            @ApiResponse(responseCode = "400", description = "No se puede inactivar la propia cuenta"),
            @ApiResponse(responseCode = "404", description = "Usuario no encontrado")
    })
    @DeleteMapping("/{id}")
    public ResponseEntity< String > eliminarEmpleado(@PathVariable Long id, Authentication authentication) {
        adminUsuarioService.eliminarEmpleado(id, authentication.getName());
        return ResponseEntity.ok("Empleado eliminado (inactivado) exitosamente.");
    }

    @Operation(summary = "Actualiza los datos basicos de un usuario (contrasena opcional, sin cambio de rol)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Usuario actualizado"),
            @ApiResponse(responseCode = "400", description = "Validacion fallida en DNI, nombre, correo o longitud de contrasena"),
            @ApiResponse(responseCode = "404", description = "Usuario no encontrado"),
            @ApiResponse(responseCode = "409", description = "DNI o correo ya registrado en otro usuario")
    })
    @PutMapping("/{id}")
    public ResponseEntity< UsuarioDTO > actualizarUsuario(@PathVariable Long id,
                                                        @Valid @RequestBody UsuarioUpdateRequest request) {
        return ResponseEntity.ok(adminUsuarioService.actualizarUsuario(id, request));
    }

    @Operation(summary = "Cambia el rol de un usuario (ADMIN <-> EMPLEADO)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Rol actualizado"),
            @ApiResponse(responseCode = "400", description = "Rol invalido, auto-degradacion o ultimo ADMIN activo"),
            @ApiResponse(responseCode = "404", description = "Usuario no encontrado")
    })
    @PutMapping("/{id}/rol")
    public ResponseEntity< UsuarioDTO > cambiarRol(@PathVariable Long id,
                                                   @Valid @RequestBody CambiarRolRequest request,
                                                   Authentication authentication) {
        return ResponseEntity.ok(adminUsuarioService.cambiarRol(id, request, authentication.getName()));
    }
}