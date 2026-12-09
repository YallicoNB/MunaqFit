package com.munaqfit.backend.controller;
import com.munaqfit.backend.dto.ClienteDTO;
import com.munaqfit.backend.service.ClienteCuentaService;
import com.munaqfit.backend.security.JwtTokenProvider;
import jakarta.validation.Valid;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.Map;
@RestController @RequestMapping("/api")
public class ClienteCuentaController {
    @org.springframework.beans.factory.annotation.Autowired private com.munaqfit.backend.service.BeneficiosService beneficios;
    @GetMapping("/cliente/beneficios") public com.munaqfit.backend.service.BeneficiosService.Resumen beneficios(Authentication a){return beneficios.consultar(clientes.buscar(a.getName()));}
    private final ClienteCuentaService clientes;private final JwtTokenProvider jwt;
    public ClienteCuentaController(ClienteCuentaService clientes,JwtTokenProvider jwt){this.clientes=clientes;this.jwt=jwt;}
    @PostMapping("/auth/cliente/registro") public ClienteDTO.Sesion registrar(@Valid @RequestBody ClienteDTO.Registro r){return clientes.registrar(r);}
    @PostMapping("/auth/cliente/login") public ClienteDTO.Sesion login(@Valid @RequestBody ClienteDTO.Login r){return clientes.login(r);}
    @PostMapping("/auth/cliente/refresh") public ClienteDTO.Sesion refresh(@RequestBody Map<String,String> r){return clientes.refresh(r.get("refreshToken"),jwt);}
    @GetMapping("/cliente/perfil") public ClienteDTO.Perfil perfil(Authentication a){return clientes.perfil(a.getName());}
}
