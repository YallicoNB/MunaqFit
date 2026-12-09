package com.munaqfit.backend.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.UUID;

@Service @RequiredArgsConstructor
public class AuditoriaService {
    private final JdbcTemplate db;
    /** Sólo metadatos explícitos, nunca cuerpos HTTP, contraseñas ni tokens. */
    @Transactional(propagation=Propagation.MANDATORY)
    public void registrar(String accion, String entidad, Long id) {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        String actor=auth==null?null:auth.getName();
        db.update("INSERT INTO auditoria_evento(id,actor_tipo,actor_identificador,accion,entidad,entidad_id,fecha_evento) VALUES(?,?,?,?,?,?,?)",
                UUID.randomUUID().toString(),actor==null?"SISTEMA":"USUARIO",actor,accion,entidad,String.valueOf(id),LocalDateTime.now());
    }
}
