package com.munaqfit.backend.service;

import com.munaqfit.backend.dto.CambiarRolRequest;
import com.munaqfit.backend.dto.PageResponse;
import com.munaqfit.backend.dto.UsuarioCreateRequest;
import com.munaqfit.backend.dto.UsuarioDTO;
import com.munaqfit.backend.dto.UsuarioUpdateRequest;
import com.munaqfit.backend.exception.CustomExceptions.BadRequestException;
import com.munaqfit.backend.exception.CustomExceptions.DuplicateException;
import com.munaqfit.backend.exception.CustomExceptions.NotFoundException;
import com.munaqfit.backend.model.Usuario;
import com.munaqfit.backend.repository.UsuarioRepository;
import com.munaqfit.backend.util.Ordenamiento;
import com.munaqfit.backend.util.Sanitizacion;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AdminUsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditoriaService auditoria;

    @Transactional(readOnly = true)
    public PageResponse< UsuarioDTO > listarUsuarios(int pagina, int tamano, String busqueda, String estado, String orden) {
        int size = Math.min(Math.max(tamano, 1), 100);
        Pageable pageable = PageRequest.of(Math.max(pagina, 0), size,
                Ordenamiento.parsear(orden,
                        Set.of("fechaCreacion", "nombreCompleto", "dni", "estado", "ultimoLogin", "rol"),
                        "fechaCreacion", Sort.Direction.DESC));

        Usuario.EstadoUsuario estadoEnum = null;
        if (estado != null && !estado.isBlank()) {
            try {
                estadoEnum = Usuario.EstadoUsuario.valueOf(estado.trim().toUpperCase());
            } catch (IllegalArgumentException ignored) {
                // Estado desconocido: se ignora el filtro en lugar de romper la lista
            }
        }

        String texto = Sanitizacion.texto(busqueda);
        Page< Usuario > page = usuarioRepository.buscarPaginado(texto, estadoEnum, pageable);
        return PageResponse.desde(page, UsuarioDTO::fromEntity);
    }

    @Transactional
    public UsuarioDTO crearEmpleado(UsuarioCreateRequest request) {
        String dni = Sanitizacion.dni(request.getDni());
        String email = Sanitizacion.email(request.getEmail());
        String nombre = Sanitizacion.texto(request.getNombreCompleto());

        if (dni == null || !dni.matches("\\d{8}") || email == null || email.isBlank()
                || nombre == null || nombre.length() < 3) {
            throw new BadRequestException("DNI, nombre y correo validos son obligatorios.");
        }

        if (usuarioRepository.existsByDni(dni)) {
            throw new DuplicateException("El DNI ya esta registrado.");
        }
        if (usuarioRepository.existsByEmail(email)) {
            throw new DuplicateException("El correo ya esta registrado.");
        }

        Usuario nuevoUsuario = new Usuario();
        nuevoUsuario.setNombreCompleto(nombre);
        nuevoUsuario.setDni(dni);
        nuevoUsuario.setEmail(email);
        nuevoUsuario.setPassword(passwordEncoder.encode(request.getPassword()));
        nuevoUsuario.setRol(Usuario.Rol.EMPLEADO);
        nuevoUsuario.setEstado(Usuario.EstadoUsuario.ACTIVO);
        nuevoUsuario.setFechaCreacion(LocalDateTime.now());

        Usuario guardado = usuarioRepository.save(nuevoUsuario);
        auditoria.registrar("CREAR","USUARIO",guardado.getId());
        return UsuarioDTO.fromEntity(guardado);
    }

    @Transactional
    public void eliminarEmpleado(Long id, String dniAdmin) {
        Usuario adminLogueado = usuarioRepository.findByDni(dniAdmin)
                .orElseThrow(() -> new NotFoundException("Administrador no encontrado"));

        if (adminLogueado.getId().equals(id)) {
            throw new BadRequestException("No puedes eliminar tu propia cuenta de administrador.");
        }

        Usuario usuarioAEliminar = usuarioRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));

        usuarioAEliminar.setEstado(Usuario.EstadoUsuario.INACTIVO);
        usuarioRepository.save(usuarioAEliminar);
        auditoria.registrar("INACTIVAR","USUARIO",id);
    }

    @Transactional
    public UsuarioDTO actualizarUsuario(Long id, UsuarioUpdateRequest request) {
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));

        String dni = Sanitizacion.dni(request.getDni());
        String email = Sanitizacion.email(request.getEmail());
        String nombre = Sanitizacion.texto(request.getNombreCompleto());

        if (dni == null || !dni.matches("\\d{8}")) {
            throw new BadRequestException("El DNI debe tener exactamente 8 digitos");
        }
        if (nombre == null || nombre.length() < 3 || nombre.length() > 100) {
            throw new BadRequestException("El nombre debe tener entre 3 y 100 caracteres");
        }
        if (email == null || email.isBlank() || email.length() > 100) {
            throw new BadRequestException("El correo no tiene un formato valido");
        }

        if (!usuario.getDni().equals(dni) && usuarioRepository.existsByDni(dni)) {
            throw new DuplicateException("El DNI ingresado ya esta registrado en otro usuario");
        }
        if (!usuario.getEmail().equalsIgnoreCase(email) && usuarioRepository.existsByEmail(email)) {
            throw new DuplicateException("El correo ingresado ya esta registrado en otro usuario");
        }

        usuario.setDni(dni);
        usuario.setNombreCompleto(nombre);
        usuario.setEmail(email);

        if (request.getPassword() != null) {
            if (request.getPassword().isBlank()) {
                throw new BadRequestException("La contrasena debe tener entre 8 y 72 caracteres");
            }
            usuario.setPassword(passwordEncoder.encode(request.getPassword()));
        }

        Usuario guardado = usuarioRepository.save(usuario);
        auditoria.registrar("ACTUALIZAR","USUARIO",guardado.getId());
        return UsuarioDTO.fromEntity(guardado);
    }

    @Transactional
    public UsuarioDTO cambiarRol(Long id, CambiarRolRequest request, String dniAdmin) {
        if (request.getRol() == null || request.getRol().trim().isEmpty()) {
            throw new BadRequestException("Debes indicar un rol.");
        }

        Usuario.Rol nuevoRol;
        try {
            nuevoRol = Usuario.Rol.valueOf(request.getRol().trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Rol invalido. Usa ADMIN o EMPLEADO.");
        }

        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));

        Usuario adminLogueado = usuarioRepository.findByDni(dniAdmin)
                .orElseThrow(() -> new NotFoundException("Administrador no encontrado"));

        if (adminLogueado.getId().equals(id) && nuevoRol != Usuario.Rol.ADMIN) {
            throw new BadRequestException("No puedes quitarte tu propio rol de administrador.");
        }

        if (usuario.getRol() == Usuario.Rol.ADMIN && nuevoRol != Usuario.Rol.ADMIN) {
            long adminsActivos = usuarioRepository.findByRol(Usuario.Rol.ADMIN).stream()
                    .filter(u -> u.getEstado() == Usuario.EstadoUsuario.ACTIVO)
                    .count();
            if (adminsActivos <= 1) {
                throw new BadRequestException("Debe existir al menos un administrador activo.");
            }
        }

        usuario.setRol(nuevoRol);
        Usuario guardado = usuarioRepository.save(usuario);
        auditoria.registrar("ACTUALIZAR","USUARIO",guardado.getId());
        return UsuarioDTO.fromEntity(guardado);
    }
}