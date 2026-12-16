package com.example.teqmed.ui.auth

import com.example.teqmed.data.local.SessionManager
import com.example.teqmed.data.local.UsuarioDao
import com.example.teqmed.data.local.UsuarioEntity
import com.example.teqmed.data.local.UsuarioSesion
import com.example.teqmed.data.remote.UsuariosApiService
import com.example.teqmed.data.remote.dto.UsuarioDto
import com.example.teqmed.data.repository.ResultadoCuenta
import com.example.teqmed.data.repository.UsuarioRepository
import com.example.teqmed.domain.model.CodigoRol
import com.example.teqmed.domain.validator.ValidadorUsuario
import com.example.teqmed.ui.perfil.PerfilViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.io.IOException

/** Registro de usuarios, recuperacion de contraseña y modificacion de perfil. */
@OptIn(ExperimentalCoroutinesApi::class)
class CuentaUsuarioTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(testDispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun dto(id: Long = 9L, email: String = "rosa@teqmed.cl") =
        UsuarioDto(id = id, rut = "66666666-6", nombre = "Rosa", email = email, rolId = 3, activo = false)

    private fun <T> error(codigo: Int): Response<T> = Response.error(codigo, "".toResponseBody(null))

    // ---------------- Validador ----------------

    @Test
    fun validadorDeClaveNuevaYConfirmacion() {
        assertNotNull(ValidadorUsuario.validarClaveNueva("").mensajeError)
        assertNotNull(ValidadorUsuario.validarClaveNueva("12345").mensajeError)
        assertTrue(ValidadorUsuario.validarClaveNueva("123456").esValido)
        assertNotNull(ValidadorUsuario.validarConfirmacion("abcdef", "").mensajeError)
        assertEquals("Las claves no coinciden", ValidadorUsuario.validarConfirmacion("abcdef", "abcdeg").mensajeError)
        assertTrue(ValidadorUsuario.validarConfirmacion("abcdef", "abcdef").esValido)
    }

    @Test
    fun cadaResultadoTieneSuMensaje() {
        assertNull(ResultadoCuenta.OK.mensajeError())
        ResultadoCuenta.entries.filter { it != ResultadoCuenta.OK }.forEach { assertNotNull(it.mensajeError()) }
    }

    // ---------------- Repositorio ----------------

    @Test
    fun repositorioRegistraYGuardaLaCuentaInactivaEnRoom() = runTest {
        val dao = mockk<UsuarioDao>(relaxed = true)
        val api = mockk<UsuariosApiService>()
        coEvery { api.registrar(any()) } returns Response.success(dto())
        val repo = UsuarioRepository(dao, api, testDispatcher)

        assertEquals(ResultadoCuenta.OK, repo.registrar("66666666-6", "Rosa", "rosa@teqmed.cl", "rosa123"))
        coVerify { dao.insertar(match { it.id == 9L && !it.activo && it.hashClave == "rosa123" }) }
    }

    @Test
    fun repositorioTraduceLosCodigosDelServidorYLaFaltaDeRed() = runTest {
        val dao = mockk<UsuarioDao>(relaxed = true)
        val api = mockk<UsuariosApiService>()
        val repo = UsuarioRepository(dao, api, testDispatcher)

        coEvery { api.registrar(any()) } returns error(409)
        assertEquals(ResultadoCuenta.DUPLICADO, repo.registrar("1-1", "A", "a@b.cl", "123456"))
        coEvery { api.registrar(any()) } returns error(400)
        assertEquals(ResultadoCuenta.DATOS_INVALIDOS, repo.registrar("1-1", "A", "a@b.cl", "123456"))
        coEvery { api.registrar(any()) } returns error(500)
        assertEquals(ResultadoCuenta.SIN_CONEXION, repo.registrar("1-1", "A", "a@b.cl", "123456"))
        coEvery { api.registrar(any()) } throws IOException("sin red")
        assertEquals(ResultadoCuenta.SIN_CONEXION, repo.registrar("1-1", "A", "a@b.cl", "123456"))

        coEvery { api.recuperarClave(any()) } returns error(404)
        assertEquals(ResultadoCuenta.DATOS_NO_COINCIDEN, repo.recuperarClave("1-1", "a@b.cl", "123456"))
        coEvery { api.recuperarClave(any()) } throws IOException("sin red")
        assertEquals(ResultadoCuenta.SIN_CONEXION, repo.recuperarClave("1-1", "a@b.cl", "123456"))

        coEvery { api.actualizarPerfil(any(), any()) } returns error(401)
        assertEquals(ResultadoCuenta.CLAVE_INCORRECTA, repo.actualizarPerfil(1, "A", "a@b.cl", "mala", ""))
        coEvery { api.actualizarPerfil(any(), any()) } throws IOException("sin red")
        assertEquals(ResultadoCuenta.SIN_CONEXION, repo.actualizarPerfil(1, "A", "a@b.cl", "x", ""))
    }

    @Test
    fun recuperarYPerfilDejanLaClaveNuevaEnRoomParaElLoginSinConexion() = runTest {
        val dao = mockk<UsuarioDao>(relaxed = true)
        val api = mockk<UsuariosApiService>()
        val local = UsuarioEntity(id = 4, rut = "12345678-9", nombre = "Jefe", email = "jefe@teqmed.cl", hashClave = "jefe123", rolId = 2)
        coEvery { dao.obtenerPorEmail("jefe@teqmed.cl") } returns local
        coEvery { dao.obtenerPorId(4) } returns local
        coEvery { api.recuperarClave(any()) } returns Response.success(dto(4, "jefe@teqmed.cl"))
        coEvery { api.actualizarPerfil(4, any()) } returns Response.success(dto(4, "jefe@teqmed.cl"))
        val repo = UsuarioRepository(dao, api, testDispatcher)

        assertEquals(ResultadoCuenta.OK, repo.recuperarClave("12345678-9", "jefe@teqmed.cl", "nueva123"))
        coVerify { dao.actualizar(match { it.hashClave == "nueva123" }) }

        // Sin clave nueva se conserva la anterior
        assertEquals(ResultadoCuenta.OK, repo.actualizarPerfil(4, "Jefe Nuevo", "jefe@teqmed.cl", "jefe123", ""))
        coVerify { dao.actualizar(match { it.nombre == "Jefe Nuevo" && it.hashClave == "jefe123" }) }
        assertEquals(ResultadoCuenta.OK, repo.actualizarPerfil(4, "Jefe", "jefe@teqmed.cl", "jefe123", "otra456"))
        coVerify { dao.actualizar(match { it.hashClave == "otra456" }) }
    }

    // ---------------- Registro ----------------

    @Test
    fun registroNoLlamaAlServidorSiElFormularioTieneErrores() {
        val repo = mockk<UsuarioRepository>()
        val vm = RegistroViewModel(repo)
        vm.onRutChange("123")
        vm.onClaveChange("abc")
        vm.onConfirmacionChange("abd")
        vm.registrar()

        val s = vm.uiState.value
        assertNotNull(s.rutError)
        assertNotNull(s.nombreError)
        assertNotNull(s.emailError)
        assertNotNull(s.claveError)
        assertNotNull(s.confirmacionError)
        assertFalse(s.registrado)
        coVerify(exactly = 0) { repo.registrar(any(), any(), any(), any()) }

        // Al escribir se limpia el error del campo
        vm.onRutChange("12345678-9")
        assertNull(vm.uiState.value.rutError)
    }

    @Test
    fun registroValidoCreaLaCuentaOMuestraElErrorDelServidor() {
        val repo = mockk<UsuarioRepository>()
        coEvery { repo.registrar("12345678-9", "Rosa Soto", "rosa@teqmed.cl", "rosa123") } returns ResultadoCuenta.OK
        val vm = RegistroViewModel(repo)
        vm.onRutChange("12345678-9")
        vm.onNombreChange("Rosa Soto")
        vm.onEmailChange("rosa@teqmed.cl")
        vm.onClaveChange("rosa123")
        vm.onConfirmacionChange("rosa123")
        vm.registrar()
        assertTrue(vm.uiState.value.registrado)
        assertNull(vm.uiState.value.errorGeneral)
        assertFalse(vm.uiState.value.cargando)

        coEvery { repo.registrar(any(), any(), any(), any()) } returns ResultadoCuenta.DUPLICADO
        val vm2 = RegistroViewModel(repo)
        vm2.onRutChange("12345678-9")
        vm2.onNombreChange("Rosa Soto")
        vm2.onEmailChange("rosa@teqmed.cl")
        vm2.onClaveChange("rosa123")
        vm2.onConfirmacionChange("rosa123")
        vm2.registrar()
        assertFalse(vm2.uiState.value.registrado)
        assertEquals("El RUT o el correo ya están registrados", vm2.uiState.value.errorGeneral)
    }

    // ---------------- Recuperar clave ----------------

    @Test
    fun recuperarClaveValidaFormularioYCambiaLaClave() {
        val repo = mockk<UsuarioRepository>()
        val vm = RecuperarClaveViewModel(repo)
        vm.recuperar()
        assertNotNull(vm.uiState.value.rutError)
        assertNotNull(vm.uiState.value.emailError)
        assertNotNull(vm.uiState.value.claveNuevaError)
        coVerify(exactly = 0) { repo.recuperarClave(any(), any(), any()) }

        coEvery { repo.recuperarClave("12345678-9", "jefe@teqmed.cl", "nueva123") } returns ResultadoCuenta.DATOS_NO_COINCIDEN
        vm.onRutChange("12345678-9")
        vm.onEmailChange("jefe@teqmed.cl")
        vm.onClaveNuevaChange("nueva123")
        vm.onConfirmacionChange("nueva123")
        vm.recuperar()
        assertFalse(vm.uiState.value.claveCambiada)
        assertEquals("El RUT y el correo no coinciden con ninguna cuenta", vm.uiState.value.errorGeneral)

        coEvery { repo.recuperarClave(any(), any(), any()) } returns ResultadoCuenta.OK
        vm.recuperar()
        assertTrue(vm.uiState.value.claveCambiada)
        assertNull(vm.uiState.value.errorGeneral)
    }

    // ---------------- Perfil ----------------

    private fun sesionMock(): SessionManager {
        val sesion = UsuarioSesion(4, "12345678-9", "Jefe", "jefe@teqmed.cl", CodigoRol.JEFE, true)
        return mockk(relaxed = true) { every { sesionActiva } returns MutableStateFlow(sesion) }
    }

    @Test
    fun perfilCargaLosDatosDeLaSesionYPideLaClaveActual() {
        val repo = mockk<UsuarioRepository>()
        val vm = PerfilViewModel(repo, sesionMock())
        assertEquals("Jefe", vm.uiState.value.nombre)
        assertEquals("jefe@teqmed.cl", vm.uiState.value.email)
        assertEquals("JEFE", vm.uiState.value.rol)

        vm.guardar()
        assertNotNull(vm.uiState.value.claveActualError)
        coVerify(exactly = 0) { repo.actualizarPerfil(any(), any(), any(), any(), any()) }

        // Si escribe una clave nueva, debe repetirla igual
        vm.onClaveActualChange("jefe123")
        vm.onClaveNuevaChange("otra456")
        vm.onConfirmacionChange("otra457")
        vm.guardar()
        assertNotNull(vm.uiState.value.confirmacionError)
    }

    @Test
    fun perfilGuardadoActualizaLaSesion() {
        val repo = mockk<UsuarioRepository>()
        val sesion = sesionMock()
        coEvery { repo.actualizarPerfil(4, "Jefe Editado", "jefe@teqmed.cl", "jefe123", "") } returns ResultadoCuenta.OK
        val vm = PerfilViewModel(repo, sesion)
        vm.onNombreChange("Jefe Editado")
        vm.onClaveActualChange("jefe123")
        vm.guardar()

        assertEquals("Perfil actualizado", vm.uiState.value.mensajeExito)
        assertEquals("", vm.uiState.value.claveActual)
        verify { sesion.actualizarPerfil("Jefe Editado", "jefe@teqmed.cl") }
    }

    @Test
    fun perfilMuestraClaveIncorrectaEnElCampoYOtrosErroresArriba() {
        val repo = mockk<UsuarioRepository>()
        val vm = PerfilViewModel(repo, sesionMock())
        vm.onClaveActualChange("mala1")

        coEvery { repo.actualizarPerfil(any(), any(), any(), any(), any()) } returns ResultadoCuenta.CLAVE_INCORRECTA
        vm.guardar()
        assertEquals("La clave actual no es correcta", vm.uiState.value.claveActualError)
        assertNull(vm.uiState.value.errorGeneral)

        coEvery { repo.actualizarPerfil(any(), any(), any(), any(), any()) } returns ResultadoCuenta.DUPLICADO
        vm.onClaveActualChange("jefe123")
        vm.guardar()
        assertNull(vm.uiState.value.claveActualError)
        assertEquals("El RUT o el correo ya están registrados", vm.uiState.value.errorGeneral)
        assertNull(vm.uiState.value.mensajeExito)
    }

    @Test
    fun registroYRecuperacionNormalizanCorreoAMinusculas() {
        val repo = mockk<UsuarioRepository>()
        coEvery { repo.registrar("18765432-1", "Camila", "camila.e2e@teqmed.cl", "clave123") } returns ResultadoCuenta.OK
        coEvery { repo.recuperarClave("18765432-1", "camila.e2e@teqmed.cl", "nueva123") } returns ResultadoCuenta.OK

        val reg = RegistroViewModel(repo)
        reg.onRutChange("18765432-1")
        reg.onNombreChange("Camila")
        reg.onEmailChange("  Camila.E2E@TeqMed.CL ")
        reg.onClaveChange("clave123")
        reg.onConfirmacionChange("clave123")
        reg.registrar()
        assertTrue(reg.uiState.value.registrado)

        val rec = RecuperarClaveViewModel(repo)
        rec.onRutChange("18765432-1")
        rec.onEmailChange(" Camila.E2E@TeqMed.CL ")
        rec.onClaveNuevaChange("nueva123")
        rec.onConfirmacionChange("nueva123")
        rec.recuperar()
        assertTrue(rec.uiState.value.claveCambiada)

        coVerify { repo.registrar("18765432-1", "Camila", "camila.e2e@teqmed.cl", "clave123") }
        coVerify { repo.recuperarClave("18765432-1", "camila.e2e@teqmed.cl", "nueva123") }
    }
}
