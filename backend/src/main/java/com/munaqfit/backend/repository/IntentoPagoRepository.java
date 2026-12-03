package com.munaqfit.backend.repository;

import com.munaqfit.backend.model.IntentoPago;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface IntentoPagoRepository extends JpaRepository<IntentoPago, Long> {
    java.util.List<IntentoPago> findTop20ByEstadoInOrderByIdAsc(java.util.Collection<IntentoPago.Estado> estados);
    Optional<IntentoPago> findByProveedorId(String proveedorId);
    Optional<IntentoPago> findByIdempotencyKey(String key);
    Optional<IntentoPago> findFirstBySesionIdOrderByIdDesc(Long sesionId);
}
