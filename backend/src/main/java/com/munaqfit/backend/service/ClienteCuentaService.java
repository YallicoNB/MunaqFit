package com.munaqfit.backend.service;
import com.munaqfit.backend.dto.ClienteDTO;
import com.munaqfit.backend.exception.CustomExceptions.*;
import com.munaqfit.backend.model.ClienteCuenta;
import com.munaqfit.backend.repository.ClienteCuentaRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.Locale;

@Service
public class ClienteCuentaService {
    private final ClienteCuentaRepository clientes;
    private final PasswordEncoder password;
    private final SesionAuthService sesiones;
    public ClienteCuentaService(ClienteCuentaRepository clientes,PasswordEncoder password,SesionAuthService sesiones) {
        this.clientes=clientes;this.password=password;this.sesiones=sesiones;
    }
    @Transactional public ClienteDTO.Sesion registrar(ClienteDTO.Registro r) {
        String email=r.email().trim().toLowerCase(Locale.ROOT);
        if(clientes.existsByEmail(email)) throw new DuplicateException("No se pudo registrar este correo. Intenta iniciar sesion.");
        ClienteCuenta c=new ClienteCuenta();c.setNombre(r.nombre().trim());c.setCelular(r.celular());
        c.setEmail(email);c.setPassword(password.encode(r.password()));c.setFechaNacimiento(r.fechaNacimiento());
        clientes.saveAndFlush(c);return abrir(c);
    }
    @Transactional(noRollbackFor=UnauthorizedException.class) public ClienteDTO.Sesion login(ClienteDTO.Login r) {
        ClienteCuenta c=clientes.findByEmail(r.email().trim().toLowerCase(Locale.ROOT)).filter(ClienteCuenta::isActivo)
                .orElseThrow(()->new UnauthorizedException("Correo o contrasena incorrectos"));
        if(c.getBloqueadoHasta()!=null&&c.getBloqueadoHasta().isAfter(LocalDateTime.now()))
            throw new UnauthorizedException("Espera cinco minutos antes de volver a intentar.");
        if(!password.matches(r.password(),c.getPassword())) {
            c.setIntentosFallidos(c.getIntentosFallidos()+1);
            if(c.getIntentosFallidos()>=3){c.setBloqueadoHasta(LocalDateTime.now().plusMinutes(5));c.setIntentosFallidos(0);}
            throw new UnauthorizedException("Correo o contrasena incorrectos");
        }
        c.setIntentosFallidos(0);c.setBloqueadoHasta(null);return abrir(c);
    }
    @Transactional public ClienteDTO.Sesion refresh(String token,com.munaqfit.backend.security.JwtTokenProvider jwt) {
        if(token==null||!jwt.validateToken(token)||!jwt.esRefreshToken(token)) throw new UnauthorizedException("Sesion invalida");
        ClienteCuenta c=buscar(jwt.getDniFromToken(token));
        var t=sesiones.rotar(token,"cliente:"+c.getId(),"CLIENTE");return new ClienteDTO.Sesion(t.token(),t.refreshToken(),"CLIENTE",perfil(c));
    }
    @Transactional(readOnly=true) public ClienteDTO.Perfil perfil(String sujeto) {return perfil(buscar(sujeto));}
    public ClienteCuenta buscar(String sujeto) {
        try {
            if(sujeto==null||!sujeto.startsWith("cliente:")) throw new NumberFormatException();
            return clientes.findById(Long.valueOf(sujeto.substring(8))).filter(ClienteCuenta::isActivo)
                    .orElseThrow(()->new UnauthorizedException("Sesion de cliente invalida"));
        } catch(NumberFormatException ex){throw new UnauthorizedException("Sesion de cliente invalida");}
    }
    private ClienteDTO.Sesion abrir(ClienteCuenta c) {
        var t=sesiones.abrir("cliente:"+c.getId(),"CLIENTE");return new ClienteDTO.Sesion(t.token(),t.refreshToken(),"CLIENTE",perfil(c));
    }
    private ClienteDTO.Perfil perfil(ClienteCuenta c){return new ClienteDTO.Perfil(c.getId(),c.getNombre(),c.getCelular(),c.getEmail(),c.getFechaNacimiento());}
}
