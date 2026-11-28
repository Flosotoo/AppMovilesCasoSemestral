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

    public record EstadoRequest(boolean activo) {}
    public record ParametroRequest(double valor, String fuenteReferencia) {}

    // --- Vehiculos ---
    @GetMapping("/vehiculos")
    public List<Vehiculo> listarVehiculos() { return vehRepo.findAll(); }

    @PostMapping("/vehiculos")
    public ResponseEntity<Vehiculo> crearVehiculo(@RequestBody Vehiculo v) {
        v.setPatente(v.getPatente().trim().toUpperCase());
        v.setActualizadoEn(System.currentTimeMillis());
        return ResponseEntity.status(HttpStatus.CREATED).body(vehRepo.save(v));
    }

    @PutMapping("/vehiculos/{patente}")
    public ResponseEntity<Vehiculo> editarVehiculo(@PathVariable String patente, @RequestBody Vehiculo datos) {
        String pat = patente.trim().toUpperCase();
        return vehRepo.findById(pat).map(ex -> {
            ex.setMarca(datos.getMarca());
            ex.setModelo(datos.getModelo());
            ex.setPropiedad(datos.getPropiedad());
            ex.setTipoCombustible(datos.getTipoCombustible());
            ex.setRendimientoKmL(datos.getRendimientoKmL());
            ex.setActivo(datos.isActivo());
            ex.setActualizadoEn(System.currentTimeMillis());
            return ResponseEntity.ok(vehRepo.save(ex));
        }).orElse(ResponseEntity.notFound().build());
    }

    @PatchMapping("/vehiculos/{patente}/estado")
    public ResponseEntity<Vehiculo> cambiarEstadoVehiculo(@PathVariable String patente, @RequestBody EstadoRequest req) {
        return vehRepo.findById(patente.trim().toUpperCase()).map(ex -> {
            ex.setActivo(req.activo());
            ex.setActualizadoEn(System.currentTimeMillis());
            return ResponseEntity.ok(vehRepo.save(ex));
        }).orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/vehiculos/{patente}")
    public ResponseEntity<Void> eliminarVehiculo(@PathVariable String patente) {
        String pat = patente.trim().toUpperCase();
        if (!vehRepo.existsById(pat)) return ResponseEntity.notFound().build();
        vehRepo.deleteById(pat);
        return ResponseEntity.noContent().build();
    }

    // --- Destinos ---
    @GetMapping("/destinos")
    public List<Destino> listarDestinos() { return destRepo.findAll(); }

    @PostMapping("/destinos")
    public ResponseEntity<Destino> crearDestino(@RequestBody Destino d) {
        d.setId(null);
        d.setActualizadoEn(System.currentTimeMillis());
        return ResponseEntity.status(HttpStatus.CREATED).body(destRepo.save(d));
    }

    @PutMapping("/destinos/{id}")
    public ResponseEntity<Destino> editarDestino(@PathVariable Long id, @RequestBody Destino datos) {
        return destRepo.findById(id).map(ex -> {
            ex.setNombreInstitucion(datos.getNombreInstitucion());
            ex.setNombreCliente(datos.getNombreCliente());
            ex.setTipoRecinto(datos.getTipoRecinto());
            ex.setComuna(datos.getComuna());
            ex.setDistanciaOficialKm(datos.getDistanciaOficialKm());
            ex.setMontoPeajeEstandar(datos.getMontoPeajeEstandar());
            ex.setActivo(datos.isActivo());
            ex.setActualizadoEn(System.currentTimeMillis());
            return ResponseEntity.ok(destRepo.save(ex));
        }).orElse(ResponseEntity.notFound().build());
    }

    @PatchMapping("/destinos/{id}/estado")
    public ResponseEntity<Destino> cambiarEstadoDestino(@PathVariable Long id, @RequestBody EstadoRequest req) {
        return destRepo.findById(id).map(ex -> {
            ex.setActivo(req.activo());
            ex.setActualizadoEn(System.currentTimeMillis());
            return ResponseEntity.ok(destRepo.save(ex));
        }).orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/destinos/{id}")
    public ResponseEntity<Void> eliminarDestino(@PathVariable Long id) {
        if (!destRepo.existsById(id)) return ResponseEntity.notFound().build();
        destRepo.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    // --- Parametros ---
    @GetMapping("/parametros")
    public List<ParametroSistema> listarParametros() { return paramRepo.findAll(); }

    @PutMapping("/parametros/{tipo}")
    public ResponseEntity<ParametroSistema> actualizarParametro(@PathVariable String tipo, @RequestBody ParametroRequest req) {
        ParametroSistema p = paramRepo.findByTipo(tipo).orElseGet(() -> new ParametroSistema(tipo, req.valor(), req.fuenteReferencia()));
        p.setValor(req.valor());
        p.setFuenteReferencia(req.fuenteReferencia() != null ? req.fuenteReferencia() : "");
        p.setFechaActualizacion(System.currentTimeMillis());
        return ResponseEntity.ok(paramRepo.save(p));
    }
}
