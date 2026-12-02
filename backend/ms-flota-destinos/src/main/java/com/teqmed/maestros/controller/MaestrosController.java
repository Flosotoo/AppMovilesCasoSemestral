package com.teqmed.maestros.controller;

import com.teqmed.maestros.model.Destino;
import com.teqmed.maestros.model.ParametroSistema;
import com.teqmed.maestros.model.Vehiculo;
import com.teqmed.maestros.repository.DestinoRepository;
import com.teqmed.maestros.repository.ParametroSistemaRepository;
import com.teqmed.maestros.repository.VehiculoRepository;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Controlador REST para catalogos maestros (vehiculos, destinos y parametros EP07). */
@RestController
@RequestMapping("/api")
public class MaestrosController {

    private final VehiculoRepository vehRepo;
    private final DestinoRepository destRepo;
    private final ParametroSistemaRepository paramRepo;

    public MaestrosController(VehiculoRepository vehRepo, DestinoRepository destRepo, ParametroSistemaRepository paramRepo) {
        this.vehRepo = vehRepo;
        this.destRepo = destRepo;
        this.paramRepo = paramRepo;
    }

    /** actualizadoEn / fechaActualizacion: hora en que se hizo el cambio en el telefono (puede llegar tarde si estaba sin conexion). */
    public record EstadoRequest(boolean activo, Long actualizadoEn) {}
    public record ParametroRequest(double valor, String fuenteReferencia, Long fechaActualizacion) {}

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

    // --- Vehiculos ---
    @GetMapping("/vehiculos")
    public List<Vehiculo> listarVehiculos() { return vehRepo.findAll(); }

    @PostMapping("/vehiculos")
    public ResponseEntity<Vehiculo> crearVehiculo(@RequestBody Vehiculo v) {
        v.setPatente(v.getPatente().trim().toUpperCase());
        long horaEnviada = v.getActualizadoEn();
        v.setActualizadoEn(horaDelCambio(horaEnviada));
        // Si ya existe con un cambio mas nuevo, no se pisa
        var existente = vehRepo.findById(v.getPatente());
        if (existente.isPresent() && esCambioAtrasado(horaEnviada, existente.get().getActualizadoEn())) {
            return ResponseEntity.ok(existente.get());
        }
        return ResponseEntity.status(HttpStatus.CREATED).body(vehRepo.save(v));
    }

    @PutMapping("/vehiculos/{patente}")
    public ResponseEntity<Vehiculo> editarVehiculo(@PathVariable String patente, @RequestBody Vehiculo datos) {
        String pat = patente.trim().toUpperCase();
        long hora = horaDelCambio(datos.getActualizadoEn());
        return vehRepo.findById(pat).map(ex -> {
            // Un cambio mas viejo (guardado sin conexion) no pisa uno mas nuevo
            if (esCambioAtrasado(datos.getActualizadoEn(), ex.getActualizadoEn())) return ResponseEntity.ok(ex);
            ex.setMarca(datos.getMarca());
            ex.setModelo(datos.getModelo());
            ex.setPropiedad(datos.getPropiedad());
            ex.setTipoCombustible(datos.getTipoCombustible());
            ex.setRendimientoKmL(datos.getRendimientoKmL());
            ex.setActivo(datos.isActivo());
            ex.setActualizadoEn(hora);
            return ResponseEntity.ok(vehRepo.save(ex));
        }).orElse(ResponseEntity.notFound().build());
    }

    @PatchMapping("/vehiculos/{patente}/estado")
    public ResponseEntity<Vehiculo> cambiarEstadoVehiculo(@PathVariable String patente, @RequestBody EstadoRequest req) {
        long hora = horaDelCambio(req.actualizadoEn());
        return vehRepo.findById(patente.trim().toUpperCase()).map(ex -> {
            if (esCambioAtrasado(req.actualizadoEn(), ex.getActualizadoEn())) return ResponseEntity.ok(ex);
            ex.setActivo(req.activo());
            ex.setActualizadoEn(hora);
            return ResponseEntity.ok(vehRepo.save(ex));
        }).orElse(ResponseEntity.notFound().build());
    }

    // Sin DELETE: un vehiculo con traslados historicos se desactiva, nunca se borra (RF-33)

    // --- Destinos ---
    @GetMapping("/destinos")
    public List<Destino> listarDestinos() { return destRepo.findAll(); }

    @PostMapping("/destinos")
    public ResponseEntity<Destino> crearDestino(@RequestBody Destino d) {
        d.setId(null);
        d.setActualizadoEn(horaDelCambio(d.getActualizadoEn()));
        return ResponseEntity.status(HttpStatus.CREATED).body(destRepo.save(d));
    }

    @PutMapping("/destinos/{id}")
    public ResponseEntity<Destino> editarDestino(@PathVariable Long id, @RequestBody Destino datos) {
        long hora = horaDelCambio(datos.getActualizadoEn());
        return destRepo.findById(id).map(ex -> {
            if (esCambioAtrasado(datos.getActualizadoEn(), ex.getActualizadoEn())) return ResponseEntity.ok(ex);
            ex.setNombreInstitucion(datos.getNombreInstitucion());
            ex.setNombreCliente(datos.getNombreCliente());
            ex.setTipoRecinto(datos.getTipoRecinto());
            ex.setComuna(datos.getComuna());
            ex.setDistanciaOficialKm(datos.getDistanciaOficialKm());
            ex.setMontoPeajeEstandar(datos.getMontoPeajeEstandar());
            ex.setActivo(datos.isActivo());
            ex.setActualizadoEn(hora);
            return ResponseEntity.ok(destRepo.save(ex));
        }).orElse(ResponseEntity.notFound().build());
    }

    @PatchMapping("/destinos/{id}/estado")
    public ResponseEntity<Destino> cambiarEstadoDestino(@PathVariable Long id, @RequestBody EstadoRequest req) {
        long hora = horaDelCambio(req.actualizadoEn());
        return destRepo.findById(id).map(ex -> {
            if (esCambioAtrasado(req.actualizadoEn(), ex.getActualizadoEn())) return ResponseEntity.ok(ex);
            ex.setActivo(req.activo());
            ex.setActualizadoEn(hora);
            return ResponseEntity.ok(destRepo.save(ex));
        }).orElse(ResponseEntity.notFound().build());
    }

    // Sin DELETE: un destino con traslados historicos se desactiva, nunca se borra (RF-33)

    // --- Parametros ---
    @GetMapping("/parametros")
    public List<ParametroSistema> listarParametros() { return paramRepo.findAll(); }

    @PutMapping("/parametros/{tipo}")
    public ResponseEntity<ParametroSistema> actualizarParametro(@PathVariable String tipo, @RequestBody ParametroRequest req) {
        long hora = horaDelCambio(req.fechaActualizacion());
        var existente = paramRepo.findByTipo(tipo);
        if (existente.isPresent() && esCambioAtrasado(req.fechaActualizacion(), existente.get().getFechaActualizacion())) {
            return ResponseEntity.ok(existente.get());
        }
        ParametroSistema p = existente.orElseGet(() -> new ParametroSistema(tipo, req.valor(), req.fuenteReferencia()));
        p.setValor(req.valor());
        p.setFuenteReferencia(req.fuenteReferencia() != null ? req.fuenteReferencia() : "");
        p.setFechaActualizacion(hora);
        return ResponseEntity.ok(paramRepo.save(p));
    }
}
