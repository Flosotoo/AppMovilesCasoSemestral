package com.teqmed.traslados.controller;

import com.teqmed.traslados.model.Peaje;
import com.teqmed.traslados.model.Traslado;
import com.teqmed.traslados.repository.TrasladoRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Controlador REST de traslados, sincronizacion idempotente y resolucion de jefatura (EP02-EP06). */
@RestController
@RequestMapping("/api/traslados")
public class TrasladoController {

    private final TrasladoRepository trasladoRepo;

    public TrasladoController(TrasladoRepository trasladoRepo) {
        this.trasladoRepo = trasladoRepo;
    }

    public record ResolucionRequest(Long jefeResolucionId, String decisionResolucion, String comentarioResolucion) {}

    @GetMapping
    public List<Traslado> listar(
            @RequestParam(required = false) Long tecnicoId,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) Long desde,
            @RequestParam(required = false) Long hasta
    ) {
        return trasladoRepo.findAll().stream()
                .filter(t -> tecnicoId == null || tecnicoId.equals(t.getTecnicoId()))
                .filter(t -> estado == null || estado.equalsIgnoreCase(t.getEstado()))
                .filter(t -> desde == null || t.getTimestampInicio() >= desde)
                .filter(t -> hasta == null || t.getTimestampInicio() <= hasta)
                .sorted(Comparator.comparingLong(Traslado::getTimestampInicio).reversed())
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<Traslado> obtener(@PathVariable String id) {
        return trasladoRepo.findById(id).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}/peajes")
    public ResponseEntity<List<Peaje>> listarPeajes(@PathVariable String id) {
        return trasladoRepo.findById(id).map(t -> ResponseEntity.ok(t.getPeajes())).orElse(ResponseEntity.notFound().build());
    }

    @PostMapping
    @Transactional
    public ResponseEntity<Traslado> guardarOSincronizar(@RequestBody Traslado entrante) {
        String id = (entrante.getId() == null || entrante.getId().isBlank())
                ? UUID.randomUUID().toString()
                : entrante.getId();

        Traslado destino = trasladoRepo.findById(id).orElseGet(() -> {
            Traslado nuevo = new Traslado();
            nuevo.setId(id);
            return nuevo;
        });
        destino.copiarCamposDesde(entrante);
        return ResponseEntity.ok(trasladoRepo.save(destino));
    }

    @PutMapping("/{id}")
    @Transactional
    public ResponseEntity<Traslado> actualizar(@PathVariable String id, @RequestBody Traslado datos) {
        return trasladoRepo.findById(id).map(existente -> {
            existente.copiarCamposDesde(datos);
            return ResponseEntity.ok(trasladoRepo.save(existente));
        }).orElse(ResponseEntity.notFound().build());
    }

    @PatchMapping("/{id}/resolucion")
    @Transactional
    public ResponseEntity<Traslado> resolver(@PathVariable String id, @RequestBody ResolucionRequest req) {
        return trasladoRepo.findById(id).map(existente -> {
            existente.setEstado(req.decisionResolucion());
            existente.setJefeResolucionId(req.jefeResolucionId());
            existente.setDecisionResolucion(req.decisionResolucion());
            existente.setComentarioResolucion(req.comentarioResolucion());
            existente.setTimestampResolucion(System.currentTimeMillis());
            return ResponseEntity.ok(trasladoRepo.save(existente));
        }).orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable String id) {
        if (!trasladoRepo.existsById(id)) return ResponseEntity.notFound().build();
        trasladoRepo.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
