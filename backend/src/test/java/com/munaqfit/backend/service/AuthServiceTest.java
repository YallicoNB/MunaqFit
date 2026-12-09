package com.munaqfit.backend.service;

import com.munaqfit.backend.config.JwtConfig;
import com.munaqfit.backend.dto.LoginRequest;
import com.munaqfit.backend.dto.LoginResponse;
import com.munaqfit.backend.exception.CustomExceptions;
import com.munaqfit.backend.model.Usuario;
import com.munaqfit.backend.repository.UsuarioRepository;
import com.munaqfit.backend.security.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UsuarioRepository usuarioRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtTokenProvider jwtTokenProvider;
    @Mock
    private JwtConfig jwtConfig;
    @Mock private SesionAuthService sesiones;

    private AuthService authService;
    private Usuario usuario;
    private LoginRequest request;

    @BeforeEach
    void setUp() {
        authService = new AuthService(usuarioRepository, passwordEncoder, jwtTokenProvider, jwtConfig,sesiones);

        usuario = new Usuario();
        usuario.setId(1L);
        usuario.setDni("12345678");
        usuario.setNombreCompleto("Noe Munaq");
        usuario.setEmail("noe@munaqfit.pe");
        usuario.setPassword("hash");
        usuario.setRol(Usuario.Rol.ADMIN);
        usuario.setEstado(Usuario.EstadoUsuario.ACTIVO);
        usuario.setIntentosFallidos(0);
        usuario.setBloqueadoHasta(null);

        request = new LoginRequest();
        request.setDni("12345678");
        request.setPassword("12345678");
    }

    @Test
    void loginCorrectoDevuelveAccessYRefresh() {
        when(usuarioRepository.findByDni("12345678")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("12345678", "hash")).thenReturn(true);
        when(sesiones.abrir("12345678","ADMIN")).thenReturn(new SesionAuthService.Tokens("access-token","refresh-token"));
        when(jwtConfig.getExpirationMs()).thenReturn(900_000L);

        LoginResponse respuesta = authService.login(request);

        assertThat(respuesta.getToken()).isEqualTo("access-token");
        assertThat(respuesta.getRefreshToken()).isEqualTo("refresh-token");
        assertThat(respuesta.getRol()).isEqualTo("ADMIN");
        assertThat(respuesta.getExpiraEn()).isEqualTo(900_000L);
        assertThat(usuario.getIntentosFallidos()).isZero();
        verify(usuarioRepository).save(usuario);
    }

    @Test
    void loginConPasswordIncorrectaSumaIntentoYFalla() {
        when(usuarioRepository.findByDni("12345678")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("12345678", "hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(CustomExceptions.UnauthorizedException.class);

        assertThat(usuario.getIntentosFallidos()).isEqualTo(1);
        verify(usuarioRepository).save(usuario);
    }

    @Test
    void tercerIntentoFallidoBloqueaLaCuenta() {
        usuario.setIntentosFallidos(2);
        when(usuarioRepository.findByDni("12345678")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("12345678", "hash")).thenReturn(false);

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(CustomExceptions.UnauthorizedException.class)
                .hasMessageContaining("Demasiados intentos");

        assertThat(usuario.getBloqueadoHasta()).isAfter(LocalDateTime.now());
        assertThat(usuario.getIntentosFallidos()).isZero();
    }

    @Test
    void cuentaBloqueadaNoPermiteLogin() {
        usuario.setBloqueadoHasta(LocalDateTime.now().plusMinutes(3));
        when(usuarioRepository.findByDni("12345678")).thenReturn(Optional.of(usuario));

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(CustomExceptions.UnauthorizedException.class)
                .hasMessageContaining("Demasiados intentos");
    }

    @Test
    void usuarioInactivoNoPuedeEntrar() {
        usuario.setEstado(Usuario.EstadoUsuario.INACTIVO);
        when(usuarioRepository.findByDni("12345678")).thenReturn(Optional.of(usuario));

        assertThatThrownBy(() -> authService.login(request))
                .isInstanceOf(CustomExceptions.UnauthorizedException.class);
    }

    @Test
    void refreshValidoRotaLosTokens() {
        when(jwtTokenProvider.validateToken("refresh-viejo")).thenReturn(true);
        when(jwtTokenProvider.esRefreshToken("refresh-viejo")).thenReturn(true);
        when(jwtTokenProvider.getDniFromToken("refresh-viejo")).thenReturn("12345678");
        when(usuarioRepository.findByDni("12345678")).thenReturn(Optional.of(usuario));
        when(sesiones.rotar("refresh-viejo","12345678","ADMIN")).thenReturn(new SesionAuthService.Tokens("access-nuevo","refresh-nuevo"));
        when(jwtConfig.getExpirationMs()).thenReturn(900_000L);

        LoginResponse respuesta = authService.refrescarToken("refresh-viejo");

        assertThat(respuesta.getToken()).isEqualTo("access-nuevo");
        assertThat(respuesta.getRefreshToken()).isEqualTo("refresh-nuevo");
    }

    @Test
    void refreshInvalidoFalla() {
        when(jwtTokenProvider.validateToken("basura")).thenReturn(false);

        assertThatThrownBy(() -> authService.refrescarToken("basura"))
                .isInstanceOf(CustomExceptions.UnauthorizedException.class);
    }

    @Test
    void accessTokenNoSirveComoRefresh() {
        when(jwtTokenProvider.validateToken("access")).thenReturn(true);
        when(jwtTokenProvider.esRefreshToken("access")).thenReturn(false);

        assertThatThrownBy(() -> authService.refrescarToken("access"))
                .isInstanceOf(CustomExceptions.UnauthorizedException.class)
                .hasMessageContaining("no es un refresh");
    }

    @Test void recuperacionEsDeUnSoloUsoYRevocaSesiones(){
        when(usuarioRepository.findByEmail("noe@munaqfit.pe")).thenReturn(Optional.of(usuario));
        when(usuarioRepository.findByDni("12345678")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.encode("ClaveNueva123")).thenReturn("hash-nuevo");
        String token=authService.solicitarRecuperacion("noe@munaqfit.pe");
        authService.resetPassword(token,"ClaveNueva123");
        assertThat(usuario.getPassword()).isEqualTo("hash-nuevo");assertThat(usuario.getIntentosFallidos()).isZero();
        assertThat(usuario.getBloqueadoHasta()).isNull();verify(sesiones).revocarTodas("12345678");
        assertThatThrownBy(()->authService.resetPassword(token,"OtraClave123")).isInstanceOf(CustomExceptions.BadRequestException.class);
    }
    @Test void correoInexistenteNoProduceTokenCanjeable(){
        when(usuarioRepository.findByEmail("noexiste@example.com")).thenReturn(Optional.empty());
        String token=authService.solicitarRecuperacion("noexiste@example.com");assertThat(token).isNotBlank();
        assertThatThrownBy(()->authService.resetPassword(token,"ClaveNueva123")).isInstanceOf(CustomExceptions.BadRequestException.class);
        verify(usuarioRepository,never()).save(any());
    }
    @Test void contrasenaCortaNoConsumeElTokenDeRecuperacion(){
        when(usuarioRepository.findByEmail("noe@munaqfit.pe")).thenReturn(Optional.of(usuario));
        String token=authService.solicitarRecuperacion("noe@munaqfit.pe");
        assertThatThrownBy(()->authService.resetPassword(token,"corta")).isInstanceOf(CustomExceptions.BadRequestException.class);
        verify(usuarioRepository,never()).save(any());
        when(usuarioRepository.findByDni("12345678")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.encode("ClaveNueva123")).thenReturn("hash-valido");
        authService.resetPassword(token,"ClaveNueva123");
        assertThat(usuario.getPassword()).isEqualTo("hash-valido");
        verify(usuarioRepository).save(usuario);
    }
    @Test void noSeRenuevaLaSesionDeUnUsuarioInactivo(){
        when(jwtTokenProvider.validateToken("refresh-qa")).thenReturn(true);when(jwtTokenProvider.esRefreshToken("refresh-qa")).thenReturn(true);
        when(jwtTokenProvider.getDniFromToken("refresh-qa")).thenReturn("12345678");when(usuarioRepository.findByDni("12345678")).thenReturn(Optional.of(usuario));
        usuario.setEstado(Usuario.EstadoUsuario.INACTIVO);
        assertThatThrownBy(()->authService.refrescarToken("refresh-qa")).isInstanceOf(CustomExceptions.UnauthorizedException.class);
        verifyNoInteractions(sesiones);
    }
}
