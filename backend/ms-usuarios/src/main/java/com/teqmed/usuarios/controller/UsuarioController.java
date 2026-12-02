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
    /** actualizadoEn: hora del cambio en el telefono (puede llegar tarde si estaba sin conexion). */
    public record EstadoRequest(boolean activo, Long actualizadoEn) {}

    /**
     * La app solo manda la hora del telefono (mayor que 0) en cambios que se guardaron sin
     * conexion. Un cambio hecho con red llega con 0 y usa la hora del servidor, asi un reloj
     * desfasado en el telefono no hace que se descarte.
     */
    static boolean traeHoraTelefono(Long horaTelefono) {
        return horaTelefono != null && horaTelefono > 0;
    }

    /** Hora a guardar: la del telefono si vino (nunca en el futuro), si no la del servidor. */
    static long horaDelCambio(Long horaTelefono) {
        long ahora = System.currentTimeMillis();
        return traeHoraTelefono(horaTelefono) ? Math.min(horaTelefono, ahora) : ahora;
    }

    /** Solo un cambio guardado sin conexion puede llegar atrasado respecto de lo que ya hay. */
    static boolean esCambioAtrasado(Long horaTelefono, long horaGuardada) {
        return traeHoraTelefono(horaTelefono) && horaTelefono < horaGuardada;
    }
    public record LoginResponse(Long id, String rut, String nombre, String email, Long rolId, String rolCodigo, boolean consentimientoUbicacion) {}

    /** Lo que la API devuelve de un usuario: todo menos la clave, que nunca sale del servidor. */
    public record UsuarioResponse(Long id, String rut, String nombre, String email, Long rolId,
                                  boolean activo, boolean primerAcceso, boolean consentimientoUbicacion,
                                  long actualizadoEn) {
        static UsuarioResponse desde(Usuario u) {
            return new UsuarioResponse(u.getId(), u.getRut(), u.getNombre(), u.getEmail(), u.getRolId(),
                    u.isActivo(), u.isPrimerAcceso(), u.isConsentimientoUbicacion(), u.getActualizadoEn());
        }
    }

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
    public List<UsuarioResponse> listarUsuarios() {
        return usuarioRepo.findAll().stream().map(UsuarioResponse::desde).toList();
    }

    @GetMapping("/usuarios/{id}")
    public ResponseEntity<UsuarioResponse> obtenerUsuario(@PathVariable Long id) {
        return usuarioRepo.findById(id)
                .map(u -> ResponseEntity.ok(UsuarioResponse.desde(u)))
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/usuarios")
    public ResponseEntity<?> crearUsuario(@RequestBody Usuario nuevo) {
        if (usuarioRepo.findByRut(nuevo.getRut()).isPresent() || usuarioRepo.findByEmailIgnoreCase(nuevo.getEmail()).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "RUT o correo ya registrado"));
        }
        nuevo.setId(null);
        nuevo.setActualizadoEn(horaDelCambio(nuevo.getActualizadoEn()));
        return ResponseEntity.status(HttpStatus.CREATED).body(UsuarioResponse.desde(usuarioRepo.save(nuevo)));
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
            return ResponseEntity.ok(UsuarioResponse.desde(usuarioRepo.save(existente)));
        }).orElse(ResponseEntity.notFound().build());
    }

    @PatchMapping("/usuarios/{id}/estado")
    public ResponseEntity<UsuarioResponse> cambiarEstado(@PathVariable Long id, @RequestBody EstadoRequest req) {
        long hora = horaDelCambio(req.actualizadoEn());
        return usuarioRepo.findById(id).map(existente -> {
            // Un cambio mas viejo (guardado sin conexion) no pisa uno mas nuevo
            if (esCambioAtrasado(req.actualizadoEn(), existente.getActualizadoEn())) return ResponseEntity.ok(UsuarioResponse.desde(existente));
            existente.setActivo(req.activo());
            existente.setActualizadoEn(hora);
            return ResponseEntity.ok(UsuarioResponse.desde(usuarioRepo.save(existente)));
        }).orElse(ResponseEntity.notFound().build());
    }

    // Sin DELETE: una cuenta se desactiva, nunca se borra, para no dejar traslados sin autor (RF-35)
}
