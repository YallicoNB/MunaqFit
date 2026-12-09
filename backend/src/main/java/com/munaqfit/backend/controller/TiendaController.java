package com.munaqfit.backend.controller;
import com.munaqfit.backend.dto.*;
import com.munaqfit.backend.service.*;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController @RequestMapping("/api")
public class TiendaController {
    private final TiendaService tienda;private final MercadoPagoCheckoutService checkout;
    @org.springframework.beans.factory.annotation.Autowired private CheckoutTransacciones tx;
    @org.springframework.beans.factory.annotation.Autowired private TerminosService terminos;
    public TiendaController(TiendaService tienda,MercadoPagoCheckoutService checkout){this.tienda=tienda;this.checkout=checkout;}
    @GetMapping("/public/tienda/catalogo") public List<TiendaDTO.BebidaPublica> catalogo(){return tienda.catalogo();}
    @GetMapping("/public/tienda/configuracion") public TiendaDTO.Configuracion configuracion(){return tienda.configuracion();}
    @GetMapping("/public/tienda/terminos") public org.springframework.http.ResponseEntity<TerminosService.Version> terminos(){
        var v=terminos.vigente();return v==null?org.springframework.http.ResponseEntity.noContent().build():org.springframework.http.ResponseEntity.ok(v);
    }
    @PostMapping("/public/tienda/pedidos") public CheckoutDTO.Sesion crear(@Valid @RequestBody TiendaDTO.Pedido r){return checkout.crearWeb(r,null);}
    @PostMapping("/cliente/pedidos") public CheckoutDTO.Sesion crearCliente(@Valid @RequestBody TiendaDTO.Pedido r,Authentication a){return checkout.crearWeb(r,a.getName());}
    @GetMapping("/cliente/pedidos") public List<CheckoutDTO.Sesion> pedidos(Authentication a){return tx.pedidosCliente(a.getName());}
    @PutMapping("/admin/configuracion/preparacion") public TiendaDTO.Configuracion tiempo(@Valid @RequestBody TiendaDTO.Tiempo r){return tienda.tiempo(r.minutos());}
}
