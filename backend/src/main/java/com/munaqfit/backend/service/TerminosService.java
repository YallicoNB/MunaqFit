package com.munaqfit.backend.service;

import com.munaqfit.backend.dto.TiendaDTO;
import com.munaqfit.backend.exception.CustomExceptions.BadRequestException;
import com.munaqfit.backend.model.Venta;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class TerminosService {
    private final JdbcTemplate db;
    public record Version(Long id, String version, String contenido, LocalDateTime vigenteDesde) {}

    @Transactional(readOnly = true)
    public Version vigente() {
        return db.query("SELECT id,version,contenido,vigente_desde FROM terminos_version " +
                "WHERE activo=1 AND vigente_desde<=? ORDER BY vigente_desde DESC,id DESC LIMIT 1",
                (rs,n) -> new Version(rs.getLong("id"),rs.getString("version"),rs.getString("contenido"),
                        rs.getTimestamp("vigente_desde").toLocalDateTime()), LocalDateTime.now())
                .stream().findFirst().orElse(null);
    }

    @Transactional(readOnly = true)
    public Version validar(TiendaDTO.Pedido pedido) {
        Version v = vigente();
        if (v == null) {
            if (Boolean.TRUE.equals(pedido.aceptaTerminos()) || pedido.terminosVersion()!=null)
                throw new BadRequestException("Los términos cambiaron. Revisa la versión vigente antes de continuar.");
            return null;
        }
        if (!Boolean.TRUE.equals(pedido.aceptaTerminos()) || !Objects.equals(v.version(),pedido.terminosVersion()))
            throw new BadRequestException("Debes aceptar la versión vigente de los términos antes de crear el pedido.");
        return v;
    }

    public void guardar(Venta venta, Version v) {
        if (v == null) return;
        db.update("INSERT INTO aceptacion_terminos " +
                "(venta_id,terminos_version_id,version_aceptada,cliente_cuenta_id,fecha_aceptacion,origen) VALUES (?,?,?,?,?,?)",
                venta.getId(),v.id(),v.version(),venta.getClienteCuenta()==null?null:venta.getClienteCuenta().getId(),
                LocalDateTime.now(),"WEB");
    }
}
