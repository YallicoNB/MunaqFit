package com.munaqfit.backend.repository;

import com.munaqfit.backend.model.CajaTurno;
import com.munaqfit.backend.model.CajaTurno.EstadoTurno;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

public interface CajaTurnoRepository extends JpaRepository< CajaTurno, Long > {
    @Query("SELECT COALESCE(SUM(p.venta.total),0) FROM Pago p WHERE p.cajaTurno.id=:turnoId " +
           "AND p.tipoPago=com.munaqfit.backend.model.Pago$TipoPago.EFECTIVO " +
           "AND p.estado=com.munaqfit.backend.model.Pago$EstadoPago.COMPLETADO " +
           "AND p.venta.estado=com.munaqfit.backend.model.Venta$EstadoVenta.PAGADO")
    BigDecimal sumarVentasDeTurno(@Param("turnoId") Long turnoId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM CajaTurno t WHERE t.usuario.id=:usuarioId AND t.estado=com.munaqfit.backend.model.CajaTurno$EstadoTurno.ABIERTO")
    Optional<CajaTurno> bloquearAbiertoParaCobro(@Param("usuarioId") Long usuarioId);

    Optional< CajaTurno > findBySolicitudAperturaId(String solicitudAperturaId);

    Optional< CajaTurno > findBySolicitudCierreId(String solicitudCierreId);

    Optional< CajaTurno > findFirstByUsuarioIdAndEstadoOrderByAbiertoEnDesc(Long usuarioId, EstadoTurno estado);

    /**
     * Suma venta.total (equivalente a monto_pagado - monto_cambio, excluyendo vueltos)
     * unicamente de ventas PAGADAS cuyo pago unico sea EFECTIVO / COMPLETADO del
     * empleado dentro del intervalo [inicio, fin) segun pago.fecha_pago.
     */
    @Query("SELECT COALESCE(SUM(v.total), 0) " +
           "FROM Pago p JOIN p.venta v " +
           "WHERE v.usuario.id = :usuarioId " +
           "AND v.estado = com.munaqfit.backend.model.Venta$EstadoVenta.PAGADO " +
           "AND p.tipoPago = com.munaqfit.backend.model.Pago$TipoPago.EFECTIVO " +
           "AND p.estado = com.munaqfit.backend.model.Pago$EstadoPago.COMPLETADO " +
           "AND p.fechaPago >= :inicio " +
           "AND p.fechaPago < :fin")
    BigDecimal sumarVentasEfectivoEnIntervalo(
            @Param("usuarioId") Long usuarioId,
            @Param("inicio") LocalDateTime inicio,
            @Param("fin") LocalDateTime fin);

    @Query(value = "SELECT t FROM CajaTurno t JOIN FETCH t.usuario u WHERE " +
                   "(:desde IS NULL OR t.abiertoEn >= :desde) " +
                   "AND (:hasta IS NULL OR t.abiertoEn < :hasta) " +
                   "AND (:usuarioId IS NULL OR u.id = :usuarioId)",
           countQuery = "SELECT COUNT(t) FROM CajaTurno t JOIN t.usuario u WHERE " +
                        "(:desde IS NULL OR t.abiertoEn >= :desde) " +
                        "AND (:hasta IS NULL OR t.abiertoEn < :hasta) " +
                        "AND (:usuarioId IS NULL OR u.id = :usuarioId)")
    Page< CajaTurno > buscarAdmin(
            @Param("desde") LocalDateTime desde,
            @Param("hasta") LocalDateTime hasta,
            @Param("usuarioId") Long usuarioId,
            Pageable pageable);
}
