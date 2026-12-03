package com.munaqfit.backend.repository;
import com.munaqfit.backend.model.ClienteCuenta;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface ClienteCuentaRepository extends JpaRepository<ClienteCuenta,Long> {
    Optional<ClienteCuenta> findByEmail(String email);
    boolean existsByEmail(String email);
}
