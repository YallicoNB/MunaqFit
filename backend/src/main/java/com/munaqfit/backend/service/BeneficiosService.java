package com.munaqfit.backend.service;

import com.munaqfit.backend.model.ClienteCuenta;
import com.munaqfit.backend.model.Venta;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.*;
import java.time.*;
import java.util.*;

/** Beneficios calculados por el servidor; reservas y cobros comparten la transacción del pedido. */
@Service @RequiredArgsConstructor
public class BeneficiosService {
    private final JdbcTemplate db;
    public record Oferta(String codigo, String periodo, BigDecimal porcentaje) {}
    public record Resumen(long pedidosPagados, long restantesParaDecimo, boolean cumpleaniosElegible,
            boolean descuentoDecimoElegible, boolean promocionesActivas, BigDecimal porcentaje, String beneficio) {}
    private LocalDate hoy() { return LocalDate.now(ZoneId.of("America/Lima")); }
    private long pagados(Long id) {
        return db.queryForObject("SELECT COUNT(*) FROM venta WHERE cliente_cuenta_id=? AND estado='PAGADO'",Long.class,id);
    }
    private List<Oferta> ofertas(ClienteCuenta cuenta) {
        LocalDate hoy=hoy(); long pagados=pagados(cuenta.getId());
        var reglas=db.queryForList("SELECT codigo,valor_descuento FROM beneficio_regla WHERE activo=1 AND tipo_descuento='PORCENTAJE' AND valor_descuento>0 AND valor_descuento<=100 AND (vigente_desde IS NULL OR vigente_desde<=?) AND (vigente_hasta IS NULL OR vigente_hasta>=?)",LocalDateTime.now(ZoneId.of("America/Lima")),LocalDateTime.now(ZoneId.of("America/Lima")));
        List<Oferta> disponibles=new ArrayList<>();
        for(var regla:reglas) {
            String codigo=(String)regla.get("codigo"); String periodo;
            if("CUMPLEANIOS".equals(codigo)) {
                LocalDate nacimiento=cuenta.getFechaNacimiento();
                if(nacimiento==null)continue;
                LocalDate fecha=nacimiento.withYear(hoy.getYear()); // 29/02 se celebra el 28/02 en años no bisiestos.
                if(!hoy.equals(fecha))continue;
                periodo=String.valueOf(hoy.getYear());
            } else if("DECIMO_PEDIDO".equals(codigo)) {
                if(pagados%10!=9)continue;
                periodo="CICLO-"+(pagados/10+1);
            } else continue;
            Integer usados=db.queryForObject("SELECT COUNT(*) FROM beneficio_canje WHERE cliente_cuenta_id=? AND beneficio_codigo=? AND periodo_clave=? AND estado<>'ANULADO'",Integer.class,cuenta.getId(),codigo,periodo);
            if(usados==0)disponibles.add(new Oferta(codigo,periodo,(BigDecimal)regla.get("valor_descuento")));
        }
        return disponibles;
    }
    @Transactional(readOnly=true) public Resumen consultar(ClienteCuenta cuenta) {
        long n=pagados(cuenta.getId()); var ofertas=ofertas(cuenta);
        var mejor=ofertas.stream().max(Comparator.comparing(Oferta::porcentaje)).orElse(null);
        return new Resumen(n,10-n%10,ofertas.stream().anyMatch(o->o.codigo().equals("CUMPLEANIOS")),
                ofertas.stream().anyMatch(o->o.codigo().equals("DECIMO_PEDIDO")),mejor!=null,
                mejor==null?BigDecimal.ZERO:mejor.porcentaje(),mejor==null?null:mejor.codigo());
    }
    public Oferta bloquearYSeleccionar(Venta venta) {
        if(venta.getOrigen()!=Venta.Origen.WEB || venta.getClienteCuenta()==null)return null;
        var cuenta=venta.getClienteCuenta();
        db.queryForObject("SELECT id FROM cliente_cuenta WHERE id=? FOR UPDATE",Long.class,cuenta.getId());
        return ofertas(cuenta).stream().max(Comparator.comparing(Oferta::porcentaje)).orElse(null);
    }
    public BigDecimal descuento(BigDecimal base, Oferta oferta) {
        return oferta==null?BigDecimal.ZERO.setScale(2):base.multiply(oferta.porcentaje()).divide(new BigDecimal("100"),2,RoundingMode.HALF_UP);
    }
    public void reservar(Venta venta, Oferta oferta) {
        if(oferta==null)return;
        // La fila de cuenta está bloqueada: permite reutilizar únicamente un canje anulado.
        int actualizados=db.update("UPDATE beneficio_canje SET venta_id=?,monto_descuento=?,estado='RESERVADO',fecha_canje=? WHERE cliente_cuenta_id=? AND beneficio_codigo=? AND periodo_clave=? AND estado='ANULADO'",
                venta.getId(),venta.getDescuento(),LocalDateTime.now(),venta.getClienteCuenta().getId(),oferta.codigo(),oferta.periodo());
        if(actualizados==0)db.update("INSERT INTO beneficio_canje(cliente_cuenta_id,beneficio_codigo,periodo_clave,venta_id,monto_descuento,estado,fecha_canje) VALUES(?,?,?,?,?,'RESERVADO',?)",
                venta.getClienteCuenta().getId(),oferta.codigo(),oferta.periodo(),venta.getId(),venta.getDescuento(),LocalDateTime.now());
    }
    public void aplicar(Long ventaId) { db.update("UPDATE beneficio_canje SET estado='APLICADO' WHERE venta_id=? AND estado='RESERVADO'",ventaId); }
    public void liberar(Long ventaId) { db.update("UPDATE beneficio_canje SET estado='ANULADO' WHERE venta_id=? AND estado='RESERVADO'",ventaId); }
}
