package com.teqmed.usuarios.controller;

import com.teqmed.usuarios.model.Rol;
import com.teqmed.usuarios.model.Usuario;
import com.teqmed.usuarios.repository.RolRepository;
import com.teqmed.usuarios.repository.UsuarioRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Endpoints REST de autenticacion, roles y gestion de cuentas (EP01). */
@RestController
@RequestMapping("/api")
public class UsuarioController {

    private final UsuarioRepository usuarioRepo;
    private final RolRepository rolRepo;

    public UsuarioController(UsuarioRepository usuarioRepo, RolRepository rolRepo) {
        this.usuarioRepo = usuarioRepo;
        this.rolRepo = rolRepo;
    }

    public record LoginRequest(String email, String clave) {}
    public record EstadoRequest(boolean activo) {}
    public record LoginResponse(Long id, String rut, String nombre, String email, Long rolId, String rolCodigo, boolean consentimientoUbicacion) {}

    @GetMapping("/roles")
    public List<Rol> listarRoles() {
        return rolRepo.findAll();
    }

    @PostMapping("/auth/login")
    public ResponseEntity<?> autenticar(@RequestBody LoginRequest req) {
        if (req.email() == null || req.clave() == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Credenciales incompletas"));
        }
        Optional<Usuario> opt = usuarioRepo.findByEmailIgnoreCase(req.email().trim());
        if (opt.isEmpty() || !opt.get().getHashClave().equals(req.clave().trim())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Correo o contraseña incorrectos"));
        }
        Usuario u = opt.get();
        if (!u.isActivo()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Cuenta desactivada"));
        }
        String rolCodigo = rolRepo.findById(u.getRolId()).map(Rol::getCodigo).orElse("TECNICO");
        return ResponseEntity.ok(new LoginResponse(
                u.getId(), u.getRut(), u.getNombre(), u.getEmail(), u.getRolId(), rolCodigo, u.isConsentimientoUbicacion()
        ));
    }

    @GetMapping("/usuarios")
    public List<Usuario> listarUsuarios() {
        return usuarioRepo.findAll();
    }

    @GetMapping("/usuarios/{id}")
    public ResponseEntity<Usuario> obtenerUsuario(@PathVariable Long id) {
        return usuarioRepo.findById(id).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/usuarios")
    public ResponseEntity<?> crearUsuario(@RequestBody Usuario nuevo) {
        if (usuarioRepo.findByRut(nuevo.getRut()).isPresent() || usuarioRepo.findByEmailIgnoreCase(nuevo.getEmail()).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "RUT o correo ya registrado"));
        }
        nuevo.setId(null);
        nuevo.setActualizadoEn(System.currentTimeMillis());
        return ResponseEntity.status(HttpStatus.CREATED).body(usuarioRepo.save(nuevo));
    }

    @PutMapping("/usuarios/{id}")
    public ResponseEntity<?> actualizarUsuario(@PathVariable Long id, @RequestBody Usuario datos) {
        return usuarioRepo.findById(id).map(existente -> {
            existente.setRut(datos.getRut());
            existente.setNombre(datos.getNombre());
            existente.setEmail(datos.getEmail());
            if (datos.getHashClave() != null && !datos.getHashClave().isBlank()) {
                existente.setHashClave(datos.getHashClave());
            }
            existente.setRolId(datos.getRolId());
            existente.setActivo(datos.isActivo());
            existente.setPrimerAcceso(datos.isPrimerAcceso());
            existente.setConsentimientoUbicacion(datos.isConsentimientoUbicacion());
            existente.setActualizadoEn(System.currentTimeMillis());
            return ResponseEntity.ok(usuarioRepo.save(existente));
        }).orElse(ResponseEntity.notFound().build());
    }

    @PatchMapping("/usuarios/{id}/estado")
    public ResponseEntity<Usuario> cambiarEstado(@PathVariable Long id, @RequestBody EstadoRequest req) {
        return usuarioRepo.findById(id).map(existente -> {
            existente.setActivo(req.activo());
            existente.setActualizadoEn(System.currentTimeMillis());
            return ResponseEntity.ok(usuarioRepo.save(existente));
        }).orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/usuarios/{id}")
    public ResponseEntity<Void> eliminarUsuario(@PathVariable Long id) {
        if (!usuarioRepo.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        usuarioRepo.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
