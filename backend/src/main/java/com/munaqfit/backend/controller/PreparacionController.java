package com.munaqfit.backend.controller;
import com.munaqfit.backend.dto.PreparacionDTO;
import com.munaqfit.backend.service.PreparacionService;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.List;
@RestController @RequestMapping("/api/empleado/preparacion")
public class PreparacionController {
    private final PreparacionService preparacion;
    public PreparacionController(PreparacionService preparacion){this.preparacion=preparacion;}
    @GetMapping public List<PreparacionDTO.Pedido> cola(){return preparacion.cola();}
    @PutMapping("/{id}") public PreparacionDTO.Pedido avanzar(@PathVariable Long id,@Valid @RequestBody PreparacionDTO.Cambio r,Authentication a){return preparacion.avanzar(id,r,a.getName());}
}
