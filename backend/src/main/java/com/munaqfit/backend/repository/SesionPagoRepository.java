package com.munaqfit.backend.repository;

import com.munaqfit.backend.model.SesionPago;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface SesionPagoRepository extends JpaRepository<SesionPago, Long> {
    Optional<SesionPago> findBySolicitudId(String solicitudId);
    Optional<SesionPago> findByToken(String token);
    boolean existsByVentaId(Long ventaId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SesionPago s where s.token = :token")
    Optional<SesionPago> bloquearPorToken(@Param("token") String token);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SesionPago s where s.id = :id")
    Optional<SesionPago> bloquearPorId(@Param("id") Long id);
}
