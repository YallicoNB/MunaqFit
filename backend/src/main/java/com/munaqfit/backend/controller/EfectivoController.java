package com.munaqfit.backend.controller;
import com.munaqfit.backend.dto.*;
import com.munaqfit.backend.service.EfectivoTransacciones;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
@RestController @RequestMapping("/api/empleado/ventas/efectivo")
public class EfectivoController {
    private final EfectivoTransacciones caja;
    public EfectivoController(EfectivoTransacciones caja){this.caja=caja;}
    @PostMapping public PagoResponseDTO cobrar(@Valid @RequestBody EfectivoDTO r,Authentication a){
        try{return caja.cobrar(r,a.getName());}
        catch(org.springframework.dao.DataIntegrityViolationException ex){return caja.cobrar(r,a.getName());}
    }
}
