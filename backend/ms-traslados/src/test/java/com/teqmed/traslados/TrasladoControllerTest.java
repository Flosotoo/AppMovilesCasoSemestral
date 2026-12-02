package com.teqmed.traslados;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class TrasladoControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @Order(1)
    void creacionUpsertIdempotenteCierreConPeajesResolucionYEliminacion() throws Exception {
        String uuid = "11111111-2222-3333-4444-555555555555";

        String checkInJson = """
                {
                  "id": "11111111-2222-3333-4444-555555555555",
                  "tecnicoId": 3,
                  "vehiculoPatente": "KJTR45",
                  "destinoId": 5,
                  "sentido": "IDA",
                  "timestampInicio": 1700000000000,
                  "odometroInicial": 10000.0,
                  "latitudInicio": -36.8269,
                  "longitudInicio": -73.0497,
                  "estado": "EN_CURSO",
                  "peajes": []
                }
                """;

        mockMvc.perform(post("/api/traslados")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkInJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id", is(uuid)))
                .andExpect(jsonPath("$.estado", is("EN_CURSO")));

        // Reenvio idempotente del mismo UUID con cierre y 2 peajes (SincronizadorTraslados)
        String cierreUpsertJson = """
                {
                  "id": "11111111-2222-3333-4444-555555555555",
                  "tecnicoId": 3,
                  "vehiculoPatente": "KJTR45",
                  "destinoId": 5,
                  "sentido": "IDA",
                  "timestampInicio": 1700000000000,
                  "timestampFin": 1700003600000,
                  "odometroInicial": 10000.0,
                  "odometroFinal": 10100.0,
                  "montoPeajes": 4500,
                  "costoTotal": 14833.33,
                  "precioLitroAplicado": 1240.0,
                  "porcentajeDesviacion": 2.04,
                  "desviacionDetectada": false,
                  "estado": "FINALIZADO",
                  "peajes": [
                    { "monto": 2500, "fotoUri": "file:///peaje1.jpg", "timestampFoto": 1700001800000 },
                    { "monto": 2000, "fotoUri": "file:///peaje2.jpg", "timestampFoto": 1700002800000 }
                  ]
                }
                """;

        mockMvc.perform(post("/api/traslados")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cierreUpsertJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado", is("FINALIZADO")))
                .andExpect(jsonPath("$.peajes", hasSize(2)));

        // Consulta de peajes 1:N
        mockMvc.perform(get("/api/traslados/" + uuid + "/peajes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        // Actualizacion via PUT reemplazando peajes sin duplicar
        mockMvc.perform(put("/api/traslados/" + uuid)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cierreUpsertJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.peajes", hasSize(2)));

        // Resolucion de Jefatura (PATCH)
        String resolucionJson = """
                {
                  "jefeResolucionId": 2,
                  "decisionResolucion": "VALIDADO",
                  "comentarioResolucion": "Ruta Chillan conforme"
                }
                """;
        mockMvc.perform(patch("/api/traslados/" + uuid + "/resolucion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resolucionJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado", is("VALIDADO")))
                .andExpect(jsonPath("$.decisionResolucion", is("VALIDADO")));

        // Filtros GET
        mockMvc.perform(get("/api/traslados").param("tecnicoId", "3").param("estado", "VALIDADO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // Sin borrado: DELETE no existe y el traslado sigue disponible para auditoria
        mockMvc.perform(delete("/api/traslados/" + uuid))
                .andExpect(status().isMethodNotAllowed());

        mockMvc.perform(get("/api/traslados/" + uuid))
                .andExpect(status().isOk());

        // Un reintento atrasado del tecnico (FINALIZADO) no devuelve atras un traslado ya VALIDADO
        mockMvc.perform(post("/api/traslados")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cierreUpsertJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado", is("VALIDADO")))
                .andExpect(jsonPath("$.decisionResolucion", is("VALIDADO")));

        // Un traslado ya VALIDADO no se puede volver a resolver
        mockMvc.perform(patch("/api/traslados/" + uuid + "/resolucion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resolucionJson))
                .andExpect(status().isConflict());
    }

    @Test
    @Order(2)
    void resolucionValidaEstadoYDecision() throws Exception {
        String uuid = "99999999-2222-3333-4444-555555555555";
        String enCursoJson = """
                {
                  "id": "99999999-2222-3333-4444-555555555555",
                  "tecnicoId": 3,
                  "vehiculoPatente": "KJTR45",
                  "destinoId": 1,
                  "timestampInicio": 1700000000000,
                  "odometroInicial": 500.0,
                  "estado": "EN_CURSO",
                  "peajes": []
                }
                """;
        mockMvc.perform(post("/api/traslados")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(enCursoJson))
                .andExpect(status().isOk());

        // No se puede resolver un traslado en curso
        mockMvc.perform(patch("/api/traslados/" + uuid + "/resolucion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jefeResolucionId\":2,\"decisionResolucion\":\"VALIDADO\",\"comentarioResolucion\":\"\"}"))
                .andExpect(status().isConflict());

        // Decision invalida
        mockMvc.perform(patch("/api/traslados/" + uuid + "/resolucion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jefeResolucionId\":2,\"decisionResolucion\":\"HOLA\",\"comentarioResolucion\":\"\"}"))
                .andExpect(status().isBadRequest());

        // Estado invalido al guardar
        mockMvc.perform(post("/api/traslados")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(enCursoJson.replace("EN_CURSO", "INVENTADO")))
                .andExpect(status().isBadRequest());

        // Traslado FINALIZADO pasa a OBSERVADO en ts=2000; una resolucion atrasada (ts=1000) recibe 409 Conflict
        String uuidObs = "88888888-2222-3333-4444-555555555555";
        mockMvc.perform(post("/api/traslados")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(enCursoJson.replace(uuid, uuidObs).replace("EN_CURSO", "FINALIZADO")))
                .andExpect(status().isOk());

        mockMvc.perform(patch("/api/traslados/" + uuidObs + "/resolucion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jefeResolucionId\":2,\"decisionResolucion\":\"OBSERVADO\",\"comentarioResolucion\":\"Revisar peaje\",\"timestampResolucion\":2000}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado", is("OBSERVADO")));

        mockMvc.perform(patch("/api/traslados/" + uuidObs + "/resolucion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jefeResolucionId\":3,\"decisionResolucion\":\"VALIDADO\",\"comentarioResolucion\":\"Ok tarde\",\"timestampResolucion\":1000}"))
                .andExpect(status().isConflict());
    }

    @Test
    @Order(3)
    void correccionDeTrasladoObservadoVuelveAFinalizadoYGuardaFoto() throws Exception {
        String uuid = "99999999-3333-3333-4444-555555555555";
        String finalizadoJson = """
                {
                  "id": "99999999-3333-3333-4444-555555555555",
                  "tecnicoId": 3,
                  "vehiculoPatente": "KJTR45",
                  "destinoId": 1,
                  "timestampInicio": 1700000000000,
                  "odometroInicial": 500.0,
                  "odometroFinal": 530.0,
                  "estado": "FINALIZADO",
                  "peajes": [{"monto": 1500, "fotoUri": "content://x", "fotoBase64": "QUJD"}]
                }
                """;
        mockMvc.perform(post("/api/traslados")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(finalizadoJson))
                .andExpect(status().isOk());

        // Solo se corrige un traslado OBSERVADO
        mockMvc.perform(put("/api/traslados/" + uuid + "/correccion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(finalizadoJson))
                .andExpect(status().isConflict());

        mockMvc.perform(patch("/api/traslados/" + uuid + "/resolucion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"jefeResolucionId\":2,\"decisionResolucion\":\"OBSERVADO\",\"comentarioResolucion\":\"Revisar odometro\"}"))
                .andExpect(status().isOk());

        // El tecnico corrige: vuelve a FINALIZADO y conserva la observacion como historial
        mockMvc.perform(put("/api/traslados/" + uuid + "/correccion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(finalizadoJson.replace("530.0", "528.0")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado", is("FINALIZADO")))
                .andExpect(jsonPath("$.odometroFinal", is(528.0)))
                .andExpect(jsonPath("$.comentarioResolucion", is("Revisar odometro")))
                .andExpect(jsonPath("$.peajes[0].fotoBase64", is("QUJD")));
    }
}
