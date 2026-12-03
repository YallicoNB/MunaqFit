package com.munaqfit.backend.repository;
import com.munaqfit.backend.model.WebhookBuzon;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.List;
public interface WebhookBuzonRepository extends JpaRepository<WebhookBuzon,String> {
    List<WebhookBuzon> findTop20ByProcesadoFalseAndProximoIntentoBeforeOrderByCreadoEnAsc(LocalDateTime ahora);
}
