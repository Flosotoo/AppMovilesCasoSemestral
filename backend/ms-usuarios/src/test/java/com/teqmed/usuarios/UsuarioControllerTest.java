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

    @Test
    @Order(4)
    void registroCreaTecnicoInactivoYRechazaDuplicadosOClaveCorta() throws Exception {
        String registro = "{\"rut\":\"66666666-6\",\"nombre\":\"Rosa Registro\",\"email\":\"rosa@teqmed.cl\",\"clave\":\"rosa123\"}";
        mockMvc.perform(post("/api/auth/registro").contentType(MediaType.APPLICATION_JSON).content(registro))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rolId", is(3)))
                .andExpect(jsonPath("$.activo", is(false)))
                .andExpect(jsonPath("$.hashClave").doesNotExist());

        // Queda pendiente de activacion: aun no puede iniciar sesion
        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"rosa@teqmed.cl\",\"clave\":\"rosa123\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/auth/registro").contentType(MediaType.APPLICATION_JSON).content(registro))
                .andExpect(status().isConflict());

        mockMvc.perform(post("/api/auth/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rut\":\"77777777-7\",\"nombre\":\"X\",\"email\":\"x@teqmed.cl\",\"clave\":\"123\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @Order(5)
    void recuperarClaveExigeRutYCorreoDeLaMismaCuenta() throws Exception {
        mockMvc.perform(post("/api/auth/recuperar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rut\":\"11111111-1\",\"email\":\"tecnico@teqmed.cl\",\"claveNueva\":\"nueva123\"}"))
                .andExpect(status().isNotFound());

        String rutGerencia = mockMvc.perform(get("/api/usuarios"))
                .andReturn().getResponse().getContentAsString()
                .replaceAll("(?s).*\"rut\"\\s*:\\s*\"([^\"]+)\"[^}]*\"email\"\\s*:\\s*\"gerencia@teqmed.cl\".*", "$1");

        mockMvc.perform(post("/api/auth/recuperar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rut\":\"" + rutGerencia + "\",\"email\":\"gerencia@teqmed.cl\",\"claveNueva\":\"gerencia456\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"gerencia@teqmed.cl\",\"clave\":\"gerencia456\"}"))
                .andExpect(status().isOk());

        // Se deja la clave de la semilla como estaba
        mockMvc.perform(post("/api/auth/recuperar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rut\":\"" + rutGerencia + "\",\"email\":\"gerencia@teqmed.cl\",\"claveNueva\":\"gerencia123\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @Order(6)
    void perfilPideClaveActualYNoPermiteCorreoDeOtraCuenta() throws Exception {
        String lista = mockMvc.perform(get("/api/usuarios")).andReturn().getResponse().getContentAsString();
        long idJefe = Long.parseLong(lista.replaceAll("(?s).*\"id\"\\s*:\\s*(\\d+)[^}]*\"email\"\\s*:\\s*\"jefe@teqmed.cl\".*", "$1"));

        mockMvc.perform(put("/api/usuarios/" + idJefe + "/perfil").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Jefe\",\"email\":\"jefe@teqmed.cl\",\"claveActual\":\"mala\",\"claveNueva\":\"\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/usuarios/" + idJefe + "/perfil").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Jefe\",\"email\":\"admin@teqmed.cl\",\"claveActual\":\"jefe123\",\"claveNueva\":\"\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(put("/api/usuarios/" + idJefe + "/perfil").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Jefe Editado\",\"email\":\"jefe@teqmed.cl\",\"claveActual\":\"jefe123\",\"claveNueva\":\"\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre", is("Jefe Editado")));
    }
}
