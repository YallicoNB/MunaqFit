package com.munaqfit.backend.service;

import com.munaqfit.backend.dto.CambiarRolRequest;
import com.munaqfit.backend.dto.UsuarioDTO;
import com.munaqfit.backend.dto.UsuarioUpdateRequest;
import com.munaqfit.backend.exception.CustomExceptions.BadRequestException;
import com.munaqfit.backend.exception.CustomExceptions.DuplicateException;
import com.munaqfit.backend.exception.CustomExceptions.NotFoundException;
import com.munaqfit.backend.model.Usuario;
import com.munaqfit.backend.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminUsuarioServiceTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private AdminUsuarioService service;
    private Usuario empleado;

    @BeforeEach
    void setUp() {
        service = new AdminUsuarioService(usuarioRepository, passwordEncoder, org.mockito.Mockito.mock(AuditoriaService.class));

        empleado = new Usuario();
        empleado.setId(2L);
        empleado.setDni("87654321");
        empleado.setNombreCompleto("Maria Perez");
        empleado.setEmail("maria@munaqfit.com");
        empleado.setPassword("$2a$10$hashOriginalConservado");
        empleado.setRol(Usuario.Rol.EMPLEADO);
        empleado.setEstado(Usuario.EstadoUsuario.ACTIVO);
    }

    @Test
    void actualizarSinPasswordConservaElHashActualYNoModificaRol() {
        UsuarioUpdateRequest req = new UsuarioUpdateRequest("Maria Perez Gomez", "87654321", "maria@munaqfit.com", null);
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(empleado));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

        UsuarioDTO dto = service.actualizarUsuario(2L, req);

        assertThat(dto.getNombreCompleto()).isEqualTo("Maria Perez Gomez");
        assertThat(dto.getRol()).isEqualTo("EMPLEADO");
        assertThat(empleado.getPassword()).isEqualTo("$2a$10$hashOriginalConservado");
        verify(passwordEncoder, never()).encode(any());
    }

    @Test
    void actualizarConPasswordValidaEncriptaYActualiza() {
        UsuarioUpdateRequest req = new UsuarioUpdateRequest("Maria Perez", "87654321", "maria@munaqfit.com", "NuevaClave123");
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(empleado));
        when(passwordEncoder.encode("NuevaClave123")).thenReturn("$2a$10$hashNuevo");
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(inv -> inv.getArgument(0));

        service.actualizarUsuario(2L, req);

        assertThat(empleado.getPassword()).isEqualTo("$2a$10$hashNuevo");
        verify(passwordEncoder).encode("NuevaClave123");
    }

    @Test
    void actualizarConPasswordEnBlancoLanza400() {
        UsuarioUpdateRequest req = new UsuarioUpdateRequest("Maria Perez", "87654321", "maria@munaqfit.com", "        ");
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(empleado));

        assertThatThrownBy(() -> service.actualizarUsuario(2L, req))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void actualizarUsuarioInexistenteLanza404() {
        UsuarioUpdateRequest req = new UsuarioUpdateRequest("Maria Perez", "87654321", "maria@munaqfit.com", null);
        when(usuarioRepository.findById(999L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.actualizarUsuario(999L, req))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void actualizarConDniOCorreoDuplicadoLanza409() {
        UsuarioUpdateRequest reqDni = new UsuarioUpdateRequest("Maria Perez", "11112222", "maria@munaqfit.com", null);
        when(usuarioRepository.findById(2L)).thenReturn(Optional.of(empleado));
        when(usuarioRepository.existsByDni("11112222")).thenReturn(true);

        assertThatThrownBy(() -> service.actualizarUsuario(2L, reqDni))
                .isInstanceOf(DuplicateException.class);

        UsuarioUpdateRequest reqEmail = new UsuarioUpdateRequest("Maria Perez", "87654321", "otro@munaqfit.com", null);
        when(usuarioRepository.existsByEmail("otro@munaqfit.com")).thenReturn(true);

        assertThatThrownBy(() -> service.actualizarUsuario(2L, reqEmail))
                .isInstanceOf(DuplicateException.class);
    }

    @Test
    void cambiarRolImpideAutoDegradacionYUltimoAdminActivo() {
        Usuario admin = new Usuario();
        admin.setId(1L);
        admin.setDni("12345678");
        admin.setRol(Usuario.Rol.ADMIN);
        admin.setEstado(Usuario.EstadoUsuario.ACTIVO);

        CambiarRolRequest aEmpleado = new CambiarRolRequest();
        aEmpleado.setRol("EMPLEADO");

        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(usuarioRepository.findByDni("12345678")).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.cambiarRol(1L, aEmpleado, "12345678"))
                .isInstanceOf(BadRequestException.class);

        when(usuarioRepository.findByDni("99999999")).thenReturn(Optional.of(empleado));
        when(usuarioRepository.findByRol(Usuario.Rol.ADMIN)).thenReturn(List.of(admin));

        assertThatThrownBy(() -> service.cambiarRol(1L, aEmpleado, "99999999"))
                .isInstanceOf(BadRequestException.class);
    }
}