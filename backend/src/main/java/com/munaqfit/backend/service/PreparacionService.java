package com.munaqfit.backend.service;
import com.munaqfit.backend.dto.*;
import com.munaqfit.backend.exception.CustomExceptions.*;
import com.munaqfit.backend.model.*;
import com.munaqfit.backend.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.*;
@Service
public class PreparacionService {
    private final VentaRepository ventas;private final PreparacionEventoRepository eventos;private final UsuarioRepository usuarios;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager entities;
    public PreparacionService(VentaRepository ventas,PreparacionEventoRepository eventos,UsuarioRepository usuarios){this.ventas=ventas;this.eventos=eventos;this.usuarios=usuarios;}
    @Transactional(propagation=org.springframework.transaction.annotation.Propagation.MANDATORY)
    public void alPagar(Venta v) {
        if(v.getEstadoPreparacion()!=Venta.EstadoPreparacion.NO_INICIADO)return;
        v.setEstadoPreparacion(Venta.EstadoPreparacion.POR_PREPARAR);
        v.setListoEstimadoEn(LocalDateTime.now().plusMinutes(v.getPreparacionMinutos()));registrar(v,null);
    }
    @Transactional(readOnly=true) public List<PreparacionDTO.Pedido> cola(){
        return ventas.findTop100ByEstadoAndEstadoPreparacionInOrderByFechaHoraAsc(Venta.EstadoVenta.PAGADO,
                List.of(Venta.EstadoPreparacion.POR_PREPARAR,Venta.EstadoPreparacion.EN_PREPARACION,Venta.EstadoPreparacion.LISTO))
                .stream().map(this::vista).toList();
    }
    @Transactional public PreparacionDTO.Pedido avanzar(Long id,PreparacionDTO.Cambio r,String dni){
        entities.flush();entities.clear();Venta v=ventas.bloquear(id).orElseThrow(()->new NotFoundException("Pedido no encontrado"));
        if(v.getEstado()!=Venta.EstadoVenta.PAGADO)throw new DuplicateException("El pedido debe estar pagado antes de prepararlo.");
        var nuevo=Venta.EstadoPreparacion.valueOf(r.estado());
        if(v.getEstadoPreparacion()==nuevo)return vista(v);
        if(!v.getEstadoPreparacion().name().equals(r.estadoAnterior())||nuevo.ordinal()!=v.getEstadoPreparacion().ordinal()+1)
            throw new DuplicateException("El pedido cambio o la transicion no es valida. Actualiza la cola.");
        v.setEstadoPreparacion(nuevo);registrar(v,usuarios.findByDni(dni).orElseThrow());return vista(v);
    }
    private void registrar(Venta v,Usuario u){var e=new PreparacionEvento();e.setVenta(v);e.setEstado(v.getEstadoPreparacion());e.setUsuario(u);eventos.save(e);}
    private PreparacionDTO.Pedido vista(Venta v){return new PreparacionDTO.Pedido(v.getId(),v.getNumeroPedido(),v.getTipoVenta().name(),v.getMesa(),
            v.getEstadoPreparacion().name(),v.getPreparacionMinutos(),v.getListoEstimadoEn(),v.getContactoNombre(),v.getNotas(),
            v.getDetalles().stream().map(d->new CheckoutDTO.Item(d.getBebida().getNombre(),d.getCantidad(),d.getSubtotal())).toList());}
}
