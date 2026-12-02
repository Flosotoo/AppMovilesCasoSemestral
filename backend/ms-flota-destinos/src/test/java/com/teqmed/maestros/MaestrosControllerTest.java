package com.teqmed.maestros;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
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
class MaestrosControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @Order(1)
    void semillasInicialesDeVehiculosDestinosYParametros() throws Exception {
        mockMvc.perform(get("/api/vehiculos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(3))));

        mockMvc.perform(get("/api/destinos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(7))));

        mockMvc.perform(get("/api/parametros"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(3))));
    }

    @Test
    @Order(2)
    void crudCompletoVehiculoYDestinoMasActualizacionParametro() throws Exception {
        // Vehiculo CRUD
        String vehJson = """
                {
                  "patente": "ZZYY99",
                  "marca": "Nissan",
                  "modelo": "Navara",
                  "propiedad": "EMPRESA",
                  "tipoCombustible": "DIESEL",
                  "rendimientoKmL": 11.5,
                  "activo": true
                }
                """;
        mockMvc.perform(post("/api/vehiculos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(vehJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.patente", is("ZZYY99")));

        String vehEditJson = """
                {
                  "patente": "ZZYY99",
                  "marca": "Nissan",
                  "modelo": "Navara PRO",
                  "propiedad": "EMPRESA",
                  "tipoCombustible": "DIESEL",
                  "rendimientoKmL": 12.5,
                  "activo": true
                }
                """;
        mockMvc.perform(put("/api/vehiculos/ZZYY99")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(vehEditJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelo", is("Navara PRO")));

        mockMvc.perform(patch("/api/vehiculos/ZZYY99/estado")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo", is(false)));

        // Baja logica: no existe DELETE y el vehiculo sigue registrado como inactivo
        mockMvc.perform(delete("/api/vehiculos/ZZYY99"))
                .andExpect(status().isMethodNotAllowed());

        // Destino CRUD
        String destJson = """
                {
                  "nombreInstitucion": "Clinica Sanatorio Aleman",
                  "nombreCliente": "Sanatorio Aleman S.A.",
                  "tipoRecinto": "CLINICA",
                  "comuna": "Concepcion",
                  "distanciaOficialKm": 6.5,
                  "montoPeajeEstandar": 0,
                  "activo": true
                }
                """;
        String respDest = mockMvc.perform(post("/api/destinos")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(destJson))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        long idDest = Long.parseLong(respDest.replaceAll(".*\"id\"\\s*:\\s*(\\d+).*", "$1"));

        String destEditJson = """
                {
                  "nombreInstitucion": "Clinica Sanatorio Aleman Pedro de Valdivia",
                  "nombreCliente": "Sanatorio Aleman S.A.",
                  "tipoRecinto": "CLINICA",
                  "comuna": "Concepcion",
                  "distanciaOficialKm": 7.2,
                  "montoPeajeEstandar": 0,
                  "activo": true
                }
                """;
        mockMvc.perform(put("/api/destinos/" + idDest)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(destEditJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.distanciaOficialKm", closeTo(7.2, 0.01)));

        mockMvc.perform(patch("/api/destinos/" + idDest + "/estado")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo", is(false)));

        mockMvc.perform(delete("/api/destinos/" + idDest))
                .andExpect(status().isMethodNotAllowed());

        // Parametro PUT
        mockMvc.perform(put("/api/parametros/PRECIO_COMBUSTIBLE_LITRO_CNE")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"valor\":1310.0,\"fuenteReferencia\":\"Ajuste Manual Administrador\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valor", closeTo(1310.0, 0.01)));
    }
}
