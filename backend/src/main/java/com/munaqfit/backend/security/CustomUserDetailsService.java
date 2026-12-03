package com.munaqfit.backend.security;

import com.munaqfit.backend.model.Usuario;
import com.munaqfit.backend.repository.UsuarioRepository;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UsuarioRepository usuarioRepository;
    private final com.munaqfit.backend.repository.ClienteCuentaRepository clientes;

    public CustomUserDetailsService(UsuarioRepository usuarioRepository, com.munaqfit.backend.repository.ClienteCuentaRepository clientes) {
        this.usuarioRepository = usuarioRepository;
        this.clientes=clientes;
    }

    @Override
    public UserDetails loadUserByUsername(String dni) throws UsernameNotFoundException {
        if(dni.startsWith("cliente:")) {
            try {
                var c=clientes.findById(Long.valueOf(dni.substring(8))).filter(com.munaqfit.backend.model.ClienteCuenta::isActivo)
                        .orElseThrow(()->new UsernameNotFoundException("Cliente no encontrado"));
                return User.withUsername(dni).password(c.getPassword()).roles("CLIENTE").build();
            } catch(NumberFormatException ex){throw new UsernameNotFoundException("Cliente no encontrado");}
        }
        Usuario usuario = usuarioRepository.findByDni(dni)
                .orElseThrow(() -> new UsernameNotFoundException("Usuario no encontrado: " + dni));

        if (usuario.getEstado() != Usuario.EstadoUsuario.ACTIVO) {
            throw new UsernameNotFoundException("Usuario inactivo: " + dni);
        }

        return User.builder()
                .username(usuario.getDni())
                .password(usuario.getPassword())
                .authorities(List.of(new SimpleGrantedAuthority("ROLE_" + usuario.getRol().name())))
                .build();
    }
}
