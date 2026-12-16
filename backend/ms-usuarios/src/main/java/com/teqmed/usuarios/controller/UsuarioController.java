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

    // ---------------- Registro, recuperacion de clave y perfil ----------------

    public record RegistroRequest(String rut, String nombre, String email, String clave) {}
    public record RecuperarRequest(String rut, String email, String claveNueva) {}
    public record PerfilRequest(String nombre, String email, String claveActual, String claveNueva) {}

    static final int LARGO_MINIMO_CLAVE = 6;

    static boolean vacio(String texto) {
        return texto == null || texto.isBlank();
    }

    /**
     * Registro desde la pantalla de login. La cuenta nace como TECNICO e INACTIVA:
     * un administrador debe activarla antes de que pueda iniciar sesion.
     */
    @PostMapping("/auth/registro")
    public ResponseEntity<?> registrar(@RequestBody RegistroRequest req) {
        if (vacio(req.rut()) || vacio(req.nombre()) || vacio(req.email()) || vacio(req.clave())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Todos los campos son obligatorios"));
        }
        if (req.clave().trim().length() < LARGO_MINIMO_CLAVE) {
            return ResponseEntity.badRequest().body(Map.of("error", "La clave debe tener al menos 6 caracteres"));
        }
        String rut = req.rut().trim();
        String email = req.email().trim();
        if (usuarioRepo.findByRut(rut).isPresent() || usuarioRepo.findByEmailIgnoreCase(email).isPresent()) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "RUT o correo ya registrado"));
        }
        Optional<Rol> tecnico = rolRepo.findByCodigo("TECNICO");
        if (tecnico.isEmpty()) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", "Rol TECNICO no existe"));
        }
        Usuario nuevo = new Usuario();
        nuevo.setRut(rut);
        nuevo.setNombre(req.nombre().trim());
        nuevo.setEmail(email);
        nuevo.setHashClave(req.clave().trim());
        nuevo.setRolId(tecnico.get().getId());
        nuevo.setActivo(false);
        nuevo.setPrimerAcceso(true);
        nuevo.setActualizadoEn(System.currentTimeMillis());
        return ResponseEntity.status(HttpStatus.CREATED).body(UsuarioResponse.desde(usuarioRepo.save(nuevo)));
    }

    /**
     * Recuperacion de clave: el usuario demuestra quien es con su RUT y su correo
     * (los dos deben ser de la misma cuenta) y elige una clave nueva.
     */
    @PostMapping("/auth/recuperar")
    public ResponseEntity<?> recuperarClave(@RequestBody RecuperarRequest req) {
        if (vacio(req.rut()) || vacio(req.email()) || vacio(req.claveNueva())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Todos los campos son obligatorios"));
        }
        if (req.claveNueva().trim().length() < LARGO_MINIMO_CLAVE) {
            return ResponseEntity.badRequest().body(Map.of("error", "La clave debe tener al menos 6 caracteres"));
        }
        Optional<Usuario> opt = usuarioRepo.findByEmailIgnoreCase(req.email().trim());
        if (opt.isEmpty() || !opt.get().getRut().equalsIgnoreCase(req.rut().trim())) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "El RUT y el correo no coinciden con ninguna cuenta"));
        }
        Usuario u = opt.get();
        u.setHashClave(req.claveNueva().trim());
        u.setActualizadoEn(System.currentTimeMillis());
        return ResponseEntity.ok(UsuarioResponse.desde(usuarioRepo.save(u)));
    }

    /** Modificacion de perfil: el propio usuario cambia nombre, correo y (opcional) su clave. */
    @PutMapping("/usuarios/{id}/perfil")
    public ResponseEntity<?> actualizarPerfil(@PathVariable Long id, @RequestBody PerfilRequest req) {
        Optional<Usuario> opt = usuarioRepo.findById(id);
        if (opt.isEmpty()) return ResponseEntity.notFound().build();
        Usuario u = opt.get();
        if (vacio(req.claveActual()) || !u.getHashClave().equals(req.claveActual().trim())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "La clave actual no es correcta"));
        }
        if (vacio(req.nombre()) || vacio(req.email())) {
            return ResponseEntity.badRequest().body(Map.of("error", "Nombre y correo son obligatorios"));
        }
        String email = req.email().trim();
        Optional<Usuario> otro = usuarioRepo.findByEmailIgnoreCase(email);
        if (otro.isPresent() && !otro.get().getId().equals(id)) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "Ese correo ya lo usa otra cuenta"));
        }
        if (!vacio(req.claveNueva())) {
            if (req.claveNueva().trim().length() < LARGO_MINIMO_CLAVE) {
                return ResponseEntity.badRequest().body(Map.of("error", "La clave debe tener al menos 6 caracteres"));
            }
            u.setHashClave(req.claveNueva().trim());
        }
        u.setNombre(req.nombre().trim());
        u.setEmail(email);
        u.setActualizadoEn(System.currentTimeMillis());
        return ResponseEntity.ok(UsuarioResponse.desde(usuarioRepo.save(u)));
    }
}
