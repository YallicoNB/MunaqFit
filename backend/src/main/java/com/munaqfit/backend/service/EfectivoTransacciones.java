package com.munaqfit.backend.service;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.munaqfit.backend.dto.*;
import com.munaqfit.backend.model.*;
import com.munaqfit.backend.repository.*;
import com.munaqfit.backend.exception.CustomExceptions.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
@Service
public class EfectivoTransacciones {
    private final SolicitudCajaRepository solicitudes;private final UsuarioRepository usuarios;
    private final VentaService ventas;private final PagoService pagos;private final PagoRepository registros;
    private final ObjectMapper json;private final TiendaService tienda;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager entities;
    @org.springframework.beans.factory.annotation.Autowired private CajaTurnoService caja;
    public EfectivoTransacciones(SolicitudCajaRepository solicitudes,UsuarioRepository usuarios,VentaService ventas,
            PagoService pagos,PagoRepository registros,ObjectMapper json,TiendaService tienda){this.solicitudes=solicitudes;this.usuarios=usuarios;
        this.ventas=ventas;this.pagos=pagos;this.registros=registros;this.json=json;this.tienda=tienda;}
    @Transactional public PagoResponseDTO cobrar(EfectivoDTO r,String dni) {
        entities.flush();entities.clear();
        String huella;
        try{huella=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json.writeValueAsBytes(r)));}
        catch(Exception ex){throw new BadRequestException("Solicitud de caja no valida");}
        var existente=solicitudes.findById(r.pedido().solicitudId()).orElse(null);
        if(existente!=null) {
            if(!existente.getUsuario().getDni().equals(dni)||!existente.getHuella().equals(huella))
                throw new DuplicateException("La solicitud ya pertenece a otro cobro.");
            return respuesta(existente.getVenta());
        }
        var u=usuarios.findByDni(dni).orElseThrow(()->new UnauthorizedException("Sesion no valida"));
        caja.bloquearCajaDeEmpleado(u.getId());
        var v=new Venta();v.setUsuario(u);v.setOrigen(Venta.Origen.CAJA);v.setTipoVenta(Venta.TipoVenta.valueOf(r.pedido().tipoVenta()));
        v.setMesa(r.pedido().mesa());v.setNotas(r.pedido().notas());v.setPreparacionMinutos(tienda.configuracion().preparacionMinutos());
        List<DetalleVenta> detalles=r.pedido().detalles().stream().map(l->{var d=new DetalleVenta();var b=new Bebida();b.setId(l.bebidaId());d.setBebida(b);d.setCantidad(l.cantidad());return d;}).toList();
        Venta guardada=ventas.procesarVenta(v,detalles);
        var s=new SolicitudCaja();s.setSolicitudId(r.pedido().solicitudId());s.setVenta(guardada);s.setUsuario(u);s.setHuella(huella);solicitudes.saveAndFlush(s);
        var p=new PagoRequest();p.setVentaId(guardada.getId());p.setMontoPagado(r.montoRecibido());p.setTipoPago("EFECTIVO");return pagos.registrarPago(p);
    }
    private PagoResponseDTO respuesta(Venta v){
        var p=registros.findByVentaId(v.getId()).orElseThrow(()->new DuplicateException("El resultado del cobro aun no esta disponible."));
        var r=new PagoResponseDTO();r.setPagoId(p.getId());r.setVentaId(v.getId());r.setNumeroPedido(v.getNumeroPedido());r.setMontoTotal(v.getTotal());
        r.setMontoPagado(p.getMontoPagado());r.setVuelto(p.getMontoCambio());r.setTipoPago(p.getTipoPago().name());r.setEstadoPago(p.getEstado().name());r.setEstadoVenta(v.getEstado().name());r.setFechaPago(p.getFechaPago());return r;
    }
}
