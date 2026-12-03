package com.munaqfit.backend.repository;
import com.munaqfit.backend.model.SesionAuth;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
public interface SesionAuthRepository extends JpaRepository<SesionAuth,String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from SesionAuth s where s.id=:id")
    Optional<SesionAuth> bloquear(@Param("id") String id);
    @Modifying @Query("update SesionAuth s set s.revocada=true where s.sujeto=:sujeto")
    int revocarSujeto(@Param("sujeto") String sujeto);
}
