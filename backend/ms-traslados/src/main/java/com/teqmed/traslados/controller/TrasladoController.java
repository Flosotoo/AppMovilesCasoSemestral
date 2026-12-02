package com.teqmed.traslados.controller;

import com.teqmed.traslados.model.Peaje;
import com.teqmed.traslados.model.Traslado;
import com.teqmed.traslados.repository.TrasladoRepository;
import org.springframework.http.HttpStatus;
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

    /** timestampResolucion: hora en que el jefe resolvio en su telefono (puede llegar tarde si estaba sin conexion). */
    public record ResolucionRequest(Long jefeResolucionId, String decisionResolucion, String comentarioResolucion, Long timestampResolucion) {}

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
        if (!Traslado.ESTADOS_VALIDOS.contains(entrante.getEstado())) {
            return ResponseEntity.badRequest().build();
        }
        String id = (entrante.getId() == null || entrante.getId().isBlank())
                ? UUID.randomUUID().toString()
                : entrante.getId();

        Traslado destino = trasladoRepo.findById(id).orElseGet(() -> {
            Traslado nuevo = new Traslado();
            nuevo.setId(id);
            return nuevo;
        });
        // Un envio atrasado (por ejemplo un reintento del tecnico despues de que el jefe ya
        // valido) no puede devolver el traslado a un estado anterior. Se responde 200 con lo
        // que ya hay en el servidor para que la app no lo siga reintentando.
        if (Traslado.nivelEstado(entrante.getEstado()) < Traslado.nivelEstado(destino.getEstado())) {
            return ResponseEntity.ok(destino);
        }
        destino.copiarCamposDesde(entrante);
        return ResponseEntity.ok(trasladoRepo.save(destino));
    }

    @PutMapping("/{id}")
    @Transactional
    public ResponseEntity<Traslado> actualizar(@PathVariable String id, @RequestBody Traslado datos) {
        if (!Traslado.ESTADOS_VALIDOS.contains(datos.getEstado())) {
            return ResponseEntity.badRequest().build();
        }
        return trasladoRepo.findById(id).map(existente -> {
            if (Traslado.nivelEstado(datos.getEstado()) < Traslado.nivelEstado(existente.getEstado())) {
                return ResponseEntity.ok(existente);
            }
            existente.copiarCamposDesde(datos);
            return ResponseEntity.ok(trasladoRepo.save(existente));
        }).orElse(ResponseEntity.notFound().build());
    }

    /**
     * Resolucion de jefatura.
     * - 400 si la decision no es VALIDADO, OBSERVADO o RECHAZADO.
     * - 409 si el traslado no esta FINALIZADO u OBSERVADO (no se resuelve uno en curso ni uno ya cerrado).
     */
    @PatchMapping("/{id}/resolucion")
    @Transactional
    public ResponseEntity<Traslado> resolver(@PathVariable String id, @RequestBody ResolucionRequest req) {
        if (req.decisionResolucion() == null || Traslado.nivelEstado(req.decisionResolucion()) != 2) {
            return ResponseEntity.badRequest().build();
        }
        return trasladoRepo.findById(id).map(existente -> {
            String actual = existente.getEstado();
            if (!"FINALIZADO".equals(actual) && !"OBSERVADO".equals(actual)) {
                return ResponseEntity.status(HttpStatus.CONFLICT).<Traslado>build();
            }
            long ahora = System.currentTimeMillis();
            Long tsReq = req.timestampResolucion();
            if ("OBSERVADO".equals(actual)
                    && tsReq != null && tsReq > 0
                    && existente.getTimestampResolucion() != null
                    && tsReq < existente.getTimestampResolucion()) {
                return ResponseEntity.status(HttpStatus.CONFLICT).<Traslado>build();
            }
            long tsFinal = (tsReq != null && tsReq > 0) ? Math.min(tsReq, ahora) : ahora;
            existente.setEstado(req.decisionResolucion());
            existente.setJefeResolucionId(req.jefeResolucionId());
            existente.setDecisionResolucion(req.decisionResolucion());
            existente.setComentarioResolucion(req.comentarioResolucion());
            existente.setTimestampResolucion(tsFinal);
            return ResponseEntity.ok(trasladoRepo.save(existente));
        }).orElse(ResponseEntity.notFound().build());
    }

    /**
     * Correccion del tecnico sobre un traslado OBSERVADO por el jefe: reemplaza los datos
     * (odometro, peajes, costo) y lo devuelve a FINALIZADO para que el jefe lo vuelva a revisar.
     * Se conserva la observacion anterior como historial.
     * - 409 si el traslado no esta OBSERVADO (por ejemplo, el jefe ya lo valido o rechazo).
     */
    @PutMapping("/{id}/correccion")
    @Transactional
    public ResponseEntity<Traslado> corregir(@PathVariable String id, @RequestBody Traslado corregido) {
        return trasladoRepo.findById(id).map(existente -> {
            if (!"OBSERVADO".equals(existente.getEstado())) {
                return ResponseEntity.status(HttpStatus.CONFLICT).<Traslado>build();
            }
            existente.copiarCamposDesde(corregido);
            existente.setEstado("FINALIZADO");
            return ResponseEntity.ok(trasladoRepo.save(existente));
        }).orElse(ResponseEntity.notFound().build());
    }

    // Sin DELETE: los traslados son registro auditable y no se borran
}
