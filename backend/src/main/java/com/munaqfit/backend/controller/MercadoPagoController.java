package com.munaqfit.backend.controller;

import com.munaqfit.backend.config.MercadoPagoConfig;
import com.munaqfit.backend.dto.CheckoutDTO;
import com.munaqfit.backend.service.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController @RequestMapping("/api")
@Tag(name="Mercado Pago Sandbox",description="Solo pagos ficticios. El enlace publico es una capacidad aleatoria temporal.")
public class MercadoPagoController {
    private final MercadoPagoConfig config;
    private final MercadoPagoCheckoutService checkout;
    private final CheckoutTransacciones tx;
    public MercadoPagoController(MercadoPagoConfig config, MercadoPagoCheckoutService checkout, CheckoutTransacciones tx) {
        this.config=config; this.checkout=checkout; this.tx=tx;
    }
    @ModelAttribute
    public void sinCache(HttpServletResponse response) {
        response.setHeader("Cache-Control","no-store"); response.setHeader("Referrer-Policy","no-referrer");
    }
    @GetMapping("/mercadopago/configuracion")
    public Map<String,Object> configuracion() { return Map.of("configurado",config.configurado(),"sandbox",true); }
    @PostMapping("/mercadopago/sesiones")
    public CheckoutDTO.Sesion crear(@Valid @RequestBody CheckoutDTO.Crear datos, Authentication auth) { return checkout.crear(datos,auth.getName()); }
    @GetMapping("/mercadopago/sesiones/{id}")
    public CheckoutDTO.Sesion caja(@PathVariable Long id, Authentication auth) { return checkout.caja(id,auth.getName()); }
    @PostMapping("/mercadopago/sesiones/{id}/renovar")
    public CheckoutDTO.Sesion renovar(@PathVariable Long id, Authentication auth) { return tx.renovar(id,auth.getName()); }
    @PostMapping("/mercadopago/sesiones/{id}/cancelar")
    public CheckoutDTO.Sesion cancelar(@PathVariable Long id, Authentication auth) { return tx.cancelar(id,auth.getName()); }
    @GetMapping("/public/pagos/{token}")
    public CheckoutDTO.Sesion ver(@PathVariable String token) { return tx.consultar(token); }
    @PostMapping("/public/pagos/{token}/pagar")
    public CheckoutDTO.Sesion pagar(@PathVariable String token, @Valid @RequestBody CheckoutDTO.Pagar datos) { return checkout.pagar(token,datos); }
    @PostMapping("/public/pagos/{token}/sincronizar")
    public CheckoutDTO.Sesion sincronizar(@PathVariable String token) { return checkout.estado(token); }
}
