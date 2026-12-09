package com.munaqfit.backend.service;

import com.munaqfit.backend.dto.CajaTurnoAbrirRequest;
import com.munaqfit.backend.dto.CajaTurnoCerrarRequest;
import com.munaqfit.backend.dto.CajaTurnoDTO;
import com.munaqfit.backend.dto.PageResponse;
import com.munaqfit.backend.exception.CustomExceptions.BadRequestException;
import com.munaqfit.backend.exception.CustomExceptions.DuplicateException;
import com.munaqfit.backend.exception.CustomExceptions.ForbiddenException;
import com.munaqfit.backend.exception.CustomExceptions.NotFoundException;
import com.munaqfit.backend.exception.CustomExceptions.UnauthorizedException;
import com.munaqfit.backend.model.CajaTurno;
import com.munaqfit.backend.model.CajaTurno.EstadoTurno;
import com.munaqfit.backend.model.Usuario;
import com.munaqfit.backend.repository.CajaTurnoRepository;
import com.munaqfit.backend.repository.UsuarioRepository;
import com.munaqfit.backend.util.Ordenamiento;
import com.munaqfit.backend.util.Sanitizacion;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.Optional;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CajaTurnoService {

    public static final ZoneId ZONA_LIMA = ZoneId.of("America/Lima");

    private final CajaTurnoRepository cajaTurnoRepository;
    private final UsuarioRepository usuarioRepository;
    private final EntityManager entityManager;

    public record ResultadoApertura(CajaTurnoDTO turno, boolean creado) {}

    /**
     * Hook transaccional para que EfectivoTransacciones serialice el cobro
     * en efectivo con un eventual cierre concurrente del mismo empleado.
     */
    public void bloquearCajaDeEmpleado(Long usuarioId) {
        if (usuarioId != null) {
            usuarioRepository.bloquearPorId(usuarioId);
        }
    }
    public CajaTurno turnoParaCobro(Long usuarioId) {
        bloquearCajaDeEmpleado(usuarioId);
        return cajaTurnoRepository.bloquearAbiertoParaCobro(usuarioId).orElse(null);
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public ResultadoApertura abrirTurno(CajaTurnoAbrirRequest request, String dniEmpleado) {
        if (request.efectivoInicial() == null || request.efectivoInicial().compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("El efectivo inicial debe ser mayor o igual a 0.");
        }

        Usuario empleado = usuarioRepository.findByDni(dniEmpleado)
                .orElseThrow(() -> new UnauthorizedException("Sesion no valida"));
        if (entityManager != null) {
            entityManager.lock(empleado, LockModeType.PESSIMISTIC_WRITE);
        } else {
            usuarioRepository.bloquearPorId(empleado.getId());
        }

        String solicitudId = request.solicitudId().trim().toLowerCase();
        BigDecimal inicialNormalizado = request.efectivoInicial().setScale(2, RoundingMode.HALF_UP);
        String huella = sha256("ABRIR|" + inicialNormalizado.toPlainString());

        Optional< CajaTurno > porSolicitud = cajaTurnoRepository.findBySolicitudAperturaId(solicitudId);
        if (porSolicitud.isPresent()) {
            CajaTurno existente = porSolicitud.get();
            if (!existente.getUsuario().getId().equals(empleado.getId())
                    || !existente.getHuellaApertura().equals(huella)) {
                throw new DuplicateException("El solicitudId ya fue utilizado en otra apertura de caja.");
            }
            CajaTurnoDTO dto = existente.getEstado() == EstadoTurno.ABIERTO
                    ? CajaTurnoDTO.desdeAbierto(existente, calcularVentasEfectivo(existente.getId()))
                    : CajaTurnoDTO.desdeCerrado(existente);
            return new ResultadoApertura(dto, false);
        }

        Optional< CajaTurno > turnoAbierto = cajaTurnoRepository
                .findFirstByUsuarioIdAndEstadoOrderByAbiertoEnDesc(empleado.getId(), EstadoTurno.ABIERTO);
        if (turnoAbierto.isPresent()) {
            throw new DuplicateException("Ya tienes un turno de caja abierto.");
        }

        CajaTurno nuevo = new CajaTurno();
        nuevo.setUsuario(empleado);
        nuevo.setEstado(EstadoTurno.ABIERTO);
        nuevo.setSolicitudAperturaId(solicitudId);
        nuevo.setHuellaApertura(huella);
        nuevo.setAbiertoEn(ahoraLima());
        nuevo.setEfectivoInicial(inicialNormalizado);

        try {
            CajaTurno guardado = cajaTurnoRepository.saveAndFlush(nuevo);
            return new ResultadoApertura(CajaTurnoDTO.desdeAbierto(guardado, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)), true);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateException("Ya tienes un turno de caja abierto.");
        }
    }

    @Transactional(readOnly = true)
    public Optional< CajaTurnoDTO > obtenerTurnoActual(String dniEmpleado) {
        Usuario empleado = usuarioRepository.findByDni(dniEmpleado)
                .orElseThrow(() -> new UnauthorizedException("Sesion no valida"));

        return cajaTurnoRepository
                .findFirstByUsuarioIdAndEstadoOrderByAbiertoEnDesc(empleado.getId(), EstadoTurno.ABIERTO)
                .map(turno -> {
                    BigDecimal ventas = calcularVentasEfectivo(turno.getId());
                    return CajaTurnoDTO.desdeAbierto(turno, ventas);
                });
    }

    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public CajaTurnoDTO cerrarTurno(Long turnoId, CajaTurnoCerrarRequest request, String dniEmpleado) {
        if (request.efectivoContado() == null || request.efectivoContado().compareTo(BigDecimal.ZERO) < 0) {
            throw new BadRequestException("El efectivo contado debe ser mayor o igual a 0.");
        }

        Usuario empleado = usuarioRepository.findByDni(dniEmpleado)
                .orElseThrow(() -> new UnauthorizedException("Sesion no valida"));

        CajaTurno turno = cajaTurnoRepository.findById(turnoId)
                .orElseThrow(() -> new NotFoundException("Turno de caja no encontrado"));

        if (!turno.getUsuario().getId().equals(empleado.getId())) {
            throw new ForbiddenException("No tienes permiso para cerrar el turno de caja de otro empleado.");
        }

        // Serializa cierre frente a cobros en efectivo concurrentes del mismo empleado
        if (entityManager != null) {
            entityManager.lock(empleado, LockModeType.PESSIMISTIC_WRITE);
        } else {
            usuarioRepository.bloquearPorId(empleado.getId());
        }
        turno = cajaTurnoRepository.findById(turnoId)
                .orElseThrow(() -> new NotFoundException("Turno de caja no encontrado"));
        if (entityManager != null) entityManager.refresh(turno,LockModeType.PESSIMISTIC_WRITE);

        String solicitudId = request.solicitudId().trim().toLowerCase();
        BigDecimal contadoNormalizado = request.efectivoContado().setScale(2, RoundingMode.HALF_UP);
        String obsLimpia = Sanitizacion.texto(request.observacion());
        if (obsLimpia != null && obsLimpia.length() > 255) {
            throw new BadRequestException("La observacion no puede superar 255 caracteres.");
        }
        String huella = sha256("CERRAR|" + turnoId + "|" + contadoNormalizado.toPlainString() + "|" + (obsLimpia != null ? obsLimpia : ""));

        // Idempotencia por solicitudId
        if (turno.getSolicitudCierreId() != null) {
            if (turno.getSolicitudCierreId().equals(solicitudId)) {
                if (!turno.getHuellaCierre().equals(huella)) {
                    throw new DuplicateException("El solicitudId ya fue utilizado con otros datos de cierre.");
                }
                return CajaTurnoDTO.desdeCerrado(turno);
            }
            throw new DuplicateException("El turno de caja ya se encuentra cerrado.");
        }

        Optional< CajaTurno > usadoEnOtroTurno = cajaTurnoRepository.findBySolicitudCierreId(solicitudId);
        if (usadoEnOtroTurno.isPresent()) {
            throw new DuplicateException("El solicitudId ya fue utilizado en otro cierre de caja.");
        }

        if (turno.getEstado() != EstadoTurno.ABIERTO) {
            throw new DuplicateException("El turno de caja ya se encuentra cerrado.");
        }

        LocalDateTime cerradoEn = ahoraLima();
        if (cerradoEn.isBefore(turno.getAbiertoEn())) {
            cerradoEn = turno.getAbiertoEn();
        }

        BigDecimal ventasEfectivo = calcularVentasEfectivo(turno.getId());
        BigDecimal efectivoEsperado = turno.getEfectivoInicial().add(ventasEfectivo).setScale(2, RoundingMode.HALF_UP);
        BigDecimal diferencia = contadoNormalizado.subtract(efectivoEsperado).setScale(2, RoundingMode.HALF_UP);

        turno.setEstado(EstadoTurno.CERRADO);
        turno.setSolicitudCierreId(solicitudId);
        turno.setHuellaCierre(huella);
        turno.setCerradoEn(cerradoEn);
        turno.setVentasEfectivo(ventasEfectivo);
        turno.setEfectivoEsperado(efectivoEsperado);
        turno.setEfectivoContado(contadoNormalizado);
        turno.setDiferencia(diferencia);
        turno.setObservacion(obsLimpia);

        CajaTurno guardado = cajaTurnoRepository.saveAndFlush(turno);
        return CajaTurnoDTO.desdeCerrado(guardado);
    }

    @Transactional(readOnly = true)
    public PageResponse< CajaTurnoDTO > listarTurnosAdmin(int pagina, int tamano, String desde, String hasta, Long usuarioId, String orden) {
        int size = Math.min(Math.max(tamano, 1), 100);
        Pageable pageable = PageRequest.of(Math.max(pagina, 0), size,
                Ordenamiento.parsear(orden,
                        Set.of("abiertoEn", "cerradoEn", "estado", "efectivoInicial", "efectivoEsperado", "efectivoContado", "diferencia"),
                        "abiertoEn", Sort.Direction.DESC));

        LocalDateTime fechaDesde = parsearFechaFiltro(desde, false);
        LocalDateTime fechaHasta = parsearFechaFiltro(hasta, true);

        Page< CajaTurno > page = cajaTurnoRepository.buscarAdmin(fechaDesde, fechaHasta, usuarioId, pageable);
        LocalDateTime ahora = ahoraLima().plusSeconds(1);

        return PageResponse.desde(page, t -> {
            if (t.getEstado() == EstadoTurno.CERRADO) {
                return CajaTurnoDTO.desdeCerrado(t);
            }
            BigDecimal ventas = calcularVentasEfectivo(t.getId());
            return CajaTurnoDTO.desdeAbierto(t, ventas);
        });
    }

    private BigDecimal calcularVentasEfectivo(Long turnoId) {
        BigDecimal suma = cajaTurnoRepository.sumarVentasDeTurno(turnoId);
        return (suma != null ? suma : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    private LocalDateTime ahoraLima() {
        return LocalDateTime.now(ZONA_LIMA).truncatedTo(ChronoUnit.SECONDS);
    }

    private LocalDateTime parsearFechaFiltro(String valor, boolean esFin) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String limpio = valor.trim();
        try {
            if (limpio.length() == 10) {
                LocalDate fecha = LocalDate.parse(limpio);
                return esFin ? fecha.plusDays(1).atStartOfDay() : fecha.atStartOfDay();
            }
            return LocalDateTime.parse(limpio);
        } catch (DateTimeParseException ex) {
            throw new BadRequestException("Formato de fecha invalido: '" + limpio + "'. Usa YYYY-MM-DD o YYYY-MM-DDTHH:mm:ss.");
        }
    }

    private String sha256(String contenido) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(contenido.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            throw new IllegalStateException("No se pudo calcular la huella de idempotencia", ex);
        }
    }
}
