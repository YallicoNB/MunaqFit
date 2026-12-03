package com.munaqfit.backend.service;

import com.munaqfit.backend.config.JwtConfig;
import com.munaqfit.backend.exception.CustomExceptions.UnauthorizedException;
import com.munaqfit.backend.model.SesionAuth;
import com.munaqfit.backend.repository.SesionAuthRepository;
import com.munaqfit.backend.security.JwtTokenProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class SesionAuthService {
    public record Tokens(String token,String refreshToken) {}
    private final SesionAuthRepository sesiones;
    private final JwtTokenProvider jwt;
    private final JwtConfig config;
    public SesionAuthService(SesionAuthRepository sesiones,JwtTokenProvider jwt,JwtConfig config) {
        this.sesiones=sesiones;this.jwt=jwt;this.config=config;
    }
    @Transactional public Tokens abrir(String sujeto,String rol) {
        SesionAuth s=new SesionAuth();s.setId(UUID.randomUUID().toString());s.setSujeto(sujeto);s.setRol(rol);
        Tokens t=emitir(s);sesiones.save(s);return t;
    }
    @Transactional public Tokens rotar(String refresh,String sujeto,String rol) {
        SesionAuth s=verificarRefresh(refresh);
        if(!s.getSujeto().equals(sujeto)||!s.getRol().equals(rol)) throw invalida();
        return emitir(s);
    }
    private Tokens emitir(SesionAuth s) {
        String refresh=jwt.generateRefreshToken(s.getSujeto(),s.getRol(),s.getId());
        s.setRefreshHash(hash(refresh));s.setExpiraEn(LocalDateTime.now().plusSeconds(config.getRefreshExpirationMs()/1000));
        return new Tokens(jwt.generateToken(s.getSujeto(),s.getRol(),s.getId()),refresh);
    }
    private SesionAuth verificarRefresh(String refresh) {
        if(refresh==null||!jwt.validateToken(refresh)||!jwt.esRefreshToken(refresh)) throw invalida();
        String id=jwt.getSesionId(refresh);if(id==null) throw invalida();
        SesionAuth s=sesiones.bloquear(id).orElseThrow(this::invalida);
        if(s.isRevocada()||s.getExpiraEn().isBefore(LocalDateTime.now())||!MessageDigest.isEqual(
                s.getRefreshHash().getBytes(StandardCharsets.UTF_8),hash(refresh).getBytes(StandardCharsets.UTF_8))) throw invalida();
        return s;
    }
    @Transactional(readOnly=true) public boolean activa(String token) {
        String id=jwt.getSesionId(token);
        // Compatibilidad de access tokens anteriores: expiran en su plazo original; sus refresh no rotan.
        if(id==null) return true;
        return sesiones.findById(id).filter(s->!s.isRevocada()&&s.getSujeto().equals(jwt.getDniFromToken(token))
                &&s.getExpiraEn().isAfter(LocalDateTime.now())).isPresent();
    }
    @Transactional public void cerrar(String bearer,String refresh) {
        String access=bearer!=null&&bearer.startsWith("Bearer ")?bearer.substring(7).trim():null;
        if(access!=null&&jwt.validateToken(access)&&!jwt.esRefreshToken(access)&&jwt.getSesionId(access)!=null) {
            sesiones.bloquear(jwt.getSesionId(access)).ifPresent(s->s.setRevocada(true));return;
        }
        SesionAuth s=verificarRefresh(refresh);s.setRevocada(true);
    }
    @Transactional public void revocarTodas(String sujeto) { sesiones.revocarSujeto(sujeto); }
    private UnauthorizedException invalida() { return new UnauthorizedException("Sesion invalida, revocada o expirada. Inicia sesion nuevamente."); }
    private String hash(String value) {
        try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}
        catch(NoSuchAlgorithmException ex){throw new IllegalStateException(ex);}
    }
}
