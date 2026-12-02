package com.teqmed.usuarios;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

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
class UsuarioControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @Order(1)
    void semillaInicialCargaCuatroRolesYCuatroUsuarios() throws Exception {
        mockMvc.perform(get("/api/roles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(4)));

        // El listado nunca expone la clave
        mockMvc.perform(get("/api/usuarios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(4))))
                .andExpect(jsonPath("$[0].hashClave").doesNotExist());
    }

    @Test
    @Order(2)
    void loginValidoRetorna200YCredencialInvalidaRetorna401() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"tecnico@teqmed.cl\",\"clave\":\"tecnico123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email", is("tecnico@teqmed.cl")))
                .andExpect(jsonPath("$.rolCodigo", is("TECNICO")));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"tecnico@teqmed.cl\",\"clave\":\"incorrecta\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Order(3)
    void crudCompletoUsuarioYBloqueoDeLoginAlDesactivar() throws Exception {
        String nuevoJson = """
                {
                  "rut": "55555555-5",
                  "nombre": "Pedro Prueba",
                  "email": "pedro@teqmed.cl",
                  "hashClave": "pedro123",
                  "rolId": 3,
                  "activo": true,
                  "primerAcceso": true,
                  "consentimientoUbicacion": false
                }
                """;

        String respuesta = mockMvc.perform(post("/api/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nuevoJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rut", is("55555555-5")))
                .andExpect(jsonPath("$.hashClave").doesNotExist())
                .andReturn().getResponse().getContentAsString();

        // Duplicado de RUT o correo devuelve 409 Conflict
        mockMvc.perform(post("/api/usuarios")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(nuevoJson))
                .andExpect(status().isConflict());

        // Extraer id creado
        long id = Long.parseLong(respuesta.replaceAll(".*\"id\"\\s*:\\s*(\\d+).*", "$1"));

        // Actualizar (PUT)
        String editadoJson = """
                {
                  "rut": "55555555-5",
                  "nombre": "Pedro Editado",
                  "email": "pedro@teqmed.cl",
                  "hashClave": "pedro123",
                  "rolId": 3,
                  "activo": true,
                  "primerAcceso": false,
                  "consentimientoUbicacion": true
                }
                """;
        mockMvc.perform(put("/api/usuarios/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(editadoJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre", is("Pedro Editado")));

        // Desactivar cuenta (PATCH) -> Login debe responder 403 Forbidden
        mockMvc.perform(patch("/api/usuarios/" + id + "/estado")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"activo\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo", is(false)));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"pedro@teqmed.cl\",\"clave\":\"pedro123\"}"))
                .andExpect(status().isForbidden());

        // Baja logica: DELETE no existe y la cuenta sigue registrada como inactiva
        mockMvc.perform(delete("/api/usuarios/" + id))
                .andExpect(status().isMethodNotAllowed());

        mockMvc.perform(get("/api/usuarios/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo", is(false)));
    }
}
