package com.munaqfit.backend.controller.Admin;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController @RequestMapping("/api/admin/auditoria")
@PreAuthorize("hasRole('ADMIN')") @RequiredArgsConstructor
public class AuditoriaController {
    private final JdbcTemplate db;
    @GetMapping public Map<String,Object> listar(@RequestParam(defaultValue="0") int pagina,
            @RequestParam(defaultValue="20") int tamano) {
        int size=Math.min(100,Math.max(1,tamano)); int page=Math.max(0,Math.min(100000,pagina));
        return Map.of("contenido",db.queryForList("SELECT id,actor_tipo,actor_identificador,accion,entidad,entidad_id,fecha_evento FROM auditoria_evento ORDER BY fecha_evento DESC,id DESC LIMIT ? OFFSET ?",size,page*size),
                "pagina",page,"tamano",size,"totalElementos",db.queryForObject("SELECT COUNT(*) FROM auditoria_evento",Long.class));
    }
}
