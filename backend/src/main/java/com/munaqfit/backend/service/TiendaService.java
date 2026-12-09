package com.munaqfit.backend.service;
import com.munaqfit.backend.dto.TiendaDTO;
import com.munaqfit.backend.repository.*;
import com.munaqfit.backend.model.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.*;
import java.util.*;

@Service
public class TiendaService {
    @org.springframework.beans.factory.annotation.Autowired private IgvService igvService;
    private final BebidaRepository bebidas;private final RecetaRepository recetas;private final ParametroRepository parametros;
    public TiendaService(BebidaRepository bebidas,RecetaRepository recetas,ParametroRepository parametros){this.bebidas=bebidas;this.recetas=recetas;this.parametros=parametros;}
    @Transactional(readOnly=true) public List<TiendaDTO.BebidaPublica> catalogo(){
        return bebidas.findByActivoTrue().stream().map(b->{int disponibles=disponibles(b.getId());return new TiendaDTO.BebidaPublica(
                b.getId(),b.getNombre(),b.getDescripcion(),b.getPrecio(),b.getImagenUrl(),b.getCategoriaNombre(),disponibles>0,disponibles);}).toList();
    }
    public int disponibles(Long bebidaId) {
        List<Receta> receta=recetas.findByBebidaId(bebidaId);if(receta.isEmpty())return 0;
        int disponibles=100;
        for(Receta r:receta){
            if(r.getCantidad()==null||r.getCantidad().signum()<=0)return 0;
            disponibles=Math.min(disponibles,r.getProducto().getStockActual().divide(r.getCantidad(),0,RoundingMode.FLOOR).intValue());
        }
        return Math.max(0,disponibles);
    }
    @Transactional(readOnly=true) public TiendaDTO.Configuracion configuracion(){
        int minutos=parametros.findByCodigo("PREPARACION_MINUTOS").map(p->Integer.parseInt(p.getValor())).orElse(10);
        BigDecimal igv=igvService.obtenerTasaIgv();
        return new TiendaDTO.Configuracion(minutos,igv,"America/Lima",true);
    }
    @Transactional public TiendaDTO.Configuracion tiempo(int minutos){
        Parametro p=parametros.findByCodigo("PREPARACION_MINUTOS").orElseThrow();p.setValor(Integer.toString(minutos));
        return configuracion();
    }
}
