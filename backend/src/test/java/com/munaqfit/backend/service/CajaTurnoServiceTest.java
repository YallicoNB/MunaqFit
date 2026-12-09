package com.munaqfit.backend.service;

import com.munaqfit.backend.dto.CajaTurnoAbrirRequest;
import com.munaqfit.backend.dto.CajaTurnoCerrarRequest;
import com.munaqfit.backend.dto.CajaTurnoDTO;
import com.munaqfit.backend.exception.CustomExceptions.BadRequestException;
import com.munaqfit.backend.exception.CustomExceptions.DuplicateException;
import com.munaqfit.backend.exception.CustomExceptions.ForbiddenException;
import com.munaqfit.backend.exception.CustomExceptions.NotFoundException;
import com.munaqfit.backend.model.CajaTurno;
import com.munaqfit.backend.model.Usuario;
import com.munaqfit.backend.repository.CajaTurnoRepository;
import com.munaqfit.backend.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CajaTurnoServiceTest {

    @Mock
    private CajaTurnoRepository cajaTurnoRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    private CajaTurnoService service;
    private Usuario empleado;
    private Usuario otroEmpleado;

    @BeforeEach
    void setUp() {
        service = new CajaTurnoService(cajaTurnoRepository, usuarioRepository, null);
        empleado = new Usuario();
        empleado.setId(2L);
        empleado.setDni("87654321");
        empleado.setNombreCompleto("Empleado Uno");

        otroEmpleado = new Usuario();
        otroEmpleado.setId(3L);
        otroEmpleado.setDni("11111111");
        otroEmpleado.setNombreCompleto("Empleado Dos");
    }

    @Test
    void aperturaIdempotenteYBloqueoDeSegundoTurnoActivo409() {
        String solId = UUID.randomUUID().toString();
        CajaTurnoAbrirRequest req = new CajaTurnoAbrirRequest(solId, new BigDecimal("100.00"));

        when(usuarioRepository.findByDni("87654321")).thenReturn(Optional.of(empleado));
        when(usuarioRepository.bloquearPorId(2L)).thenReturn(Optional.of(empleado));
        when(cajaTurnoRepository.findBySolicitudAperturaId(solId)).thenReturn(Optional.empty());
        when(cajaTurnoRepository.findFirstByUsuarioIdAndEstadoOrderByAbiertoEnDesc(2L, CajaTurno.EstadoTurno.ABIERTO))
                .thenReturn(Optional.empty());
        when(cajaTurnoRepository.saveAndFlush(any(CajaTurno.class))).thenAnswer(inv -> {
            CajaTurno t = inv.getArgument(0);
            t.setId(1L);
            return t;
        });

        CajaTurnoService.ResultadoApertura primera = service.abrirTurno(req, "87654321");
        assertThat(primera.creado()).isTrue();
        assertThat(primera.turno().efectivoInicial()).isEqualByComparingTo("100.00");

        // Reintento con mismo solicitudId y mismo cuerpo -> idempotente (creado = false)
        CajaTurno guardado = new CajaTurno();
        guardado.setId(1L);
        guardado.setUsuario(empleado);
        guardado.setEstado(CajaTurno.EstadoTurno.ABIERTO);
        guardado.setSolicitudAperturaId(solId);
        guardado.setHuellaApertura("1b16b1df538ba12dc3f97edbb85caa7050d46c148134290feba80f8236c83db9");
        // Usamos el mismo hash real generado en la primera apertura capturando el objeto
        verify(cajaTurnoRepository).saveAndFlush(argThat(t -> {
            when(cajaTurnoRepository.findBySolicitudAperturaId(solId)).thenReturn(Optional.of(t));
            return true;
        }));
        when(cajaTurnoRepository.sumarVentasEfectivoEnIntervalo(eq(2L), any(), any())).thenReturn(BigDecimal.ZERO);

        CajaTurnoService.ResultadoApertura repetida = service.abrirTurno(req, "87654321");
        assertThat(repetida.creado()).isFalse();
        assertThat(repetida.turno().id()).isEqualTo(1L);

        // Nuevo solicitudId mientras ya existe turno abierto -> 409 Conflict
        String otroSolId = UUID.randomUUID().toString();
        when(cajaTurnoRepository.findBySolicitudAperturaId(otroSolId)).thenReturn(Optional.empty());
        when(cajaTurnoRepository.findFirstByUsuarioIdAndEstadoOrderByAbiertoEnDesc(2L, CajaTurno.EstadoTurno.ABIERTO))
                .thenReturn(Optional.of(guardado));

        assertThatThrownBy(() -> service.abrirTurno(new CajaTurnoAbrirRequest(otroSolId, new BigDecimal("50.00")), "87654321"))
                .isInstanceOf(DuplicateException.class);
    }

    @Test
    void cierreCalculaDiferenciaInmutableYValidaPermisos403Y404() {
        String solCierre = UUID.randomUUID().toString();
        CajaTurno abierto = new CajaTurno();
        abierto.setId(10L);
        abierto.setUsuario(empleado);
        abierto.setEstado(CajaTurno.EstadoTurno.ABIERTO);
        abierto.setAbiertoEn(LocalDateTime.now(CajaTurnoService.ZONA_LIMA).minusHours(2));
        abierto.setEfectivoInicial(new BigDecimal("100.00"));

        // 404 inexistente
        when(usuarioRepository.findByDni("87654321")).thenReturn(Optional.of(empleado));
        when(cajaTurnoRepository.findById(999L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.cerrarTurno(999L, new CajaTurnoCerrarRequest(solCierre, BigDecimal.TEN, null), "87654321"))
                .isInstanceOf(NotFoundException.class);

        // 403 turno de otro empleado
        when(usuarioRepository.findByDni("11111111")).thenReturn(Optional.of(otroEmpleado));
        when(cajaTurnoRepository.findById(10L)).thenReturn(Optional.of(abierto));
        assertThatThrownBy(() -> service.cerrarTurno(10L, new CajaTurnoCerrarRequest(solCierre, BigDecimal.TEN, null), "11111111"))
                .isInstanceOf(ForbiddenException.class);

        // 200 cierre exitoso: inicial 100.00 + ventasEfectivo 37.76 = esperado 137.76; contado 135.00 -> diferencia -2.76
        when(usuarioRepository.bloquearPorId(2L)).thenReturn(Optional.of(empleado));
        when(cajaTurnoRepository.findBySolicitudCierreId(solCierre)).thenReturn(Optional.empty());
        when(cajaTurnoRepository.sumarVentasEfectivoEnIntervalo(eq(2L), any(), any())).thenReturn(new BigDecimal("37.76"));
        when(cajaTurnoRepository.saveAndFlush(any(CajaTurno.class))).thenAnswer(inv -> inv.getArgument(0));

        CajaTurnoDTO cerrado = service.cerrarTurno(10L, new CajaTurnoCerrarRequest(solCierre, new BigDecimal("135.00"), "Faltante menor"), "87654321");
        assertThat(cerrado.estado()).isEqualTo("CERRADO");
        assertThat(cerrado.efectivoEsperado()).isEqualByComparingTo("137.76");
        assertThat(cerrado.efectivoContado()).isEqualByComparingTo("135.00");
        assertThat(cerrado.diferencia()).isEqualByComparingTo("-2.76");

        // Repeticion idempotente del cierre devuelve la misma instantanea sin recalcular
        CajaTurnoDTO repetido = service.cerrarTurno(10L, new CajaTurnoCerrarRequest(solCierre, new BigDecimal("135.00"), "Faltante menor"), "87654321");
        assertThat(repetido.diferencia()).isEqualByComparingTo("-2.76");
        verify(cajaTurnoRepository, times(1)).saveAndFlush(any(CajaTurno.class));
    }

    @Test
    void rechazaImporteNegativo400() {
        assertThatThrownBy(() -> service.abrirTurno(
                new CajaTurnoAbrirRequest(UUID.randomUUID().toString(), new BigDecimal("-1.00")), "87654321"))
                .isInstanceOf(BadRequestException.class);
    }
}