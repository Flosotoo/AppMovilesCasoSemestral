package com.example.teqmed.ui.auth

import com.example.teqmed.data.local.RolDao
import com.example.teqmed.data.local.RolEntity
import com.example.teqmed.data.local.RolPermisoDao
import com.example.teqmed.data.local.SessionManager
import com.example.teqmed.data.local.UsuarioDao
import com.example.teqmed.data.local.UsuarioEntity
import com.example.teqmed.data.repository.ResultadoLoginRemoto
import com.example.teqmed.data.repository.UsuarioRepository
import com.example.teqmed.domain.model.CodigoRol
import io.mockk.coEvery
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AuthViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(testDispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun loginValidoGuardaSesionYExponeUsuarioAutenticado() = runTest {
        val usuarioDao = mockk<UsuarioDao>()
        val rolDao = mockk<RolDao>()
        val rolPermisoDao = mockk<RolPermisoDao>()
        val sessionManager = mockk<SessionManager>(relaxed = true)

        val user = UsuarioEntity(1L, "33333333-3", "Juan", "tecnico@teqmed.cl", "tecnico123", 3L, activo = true, consentimientoUbicacion = true)
        coEvery { usuarioDao.autenticar("tecnico@teqmed.cl", "tecnico123") } returns user
        coEvery { rolDao.obtenerPorId(3L) } returns RolEntity(3L, "TECNICO", "Técnico")
        coEvery { rolPermisoDao.obtenerCodigosPermisosDeRol(3L) } returns listOf("REGISTRAR_TRASLADO")

        val vm = AuthViewModel(usuarioDao, rolDao, rolPermisoDao, sessionManager)
        vm.onEmailChange("tecnico@teqmed.cl")
        vm.onClaveChange("tecnico123")
        vm.iniciarSesion()

        assertNotNull(vm.uiState.value.usuarioAutenticado)
        assertEquals(CodigoRol.TECNICO, vm.uiState.value.usuarioAutenticado?.rol)
        verify { sessionManager.guardarSesion(1L, "33333333-3", "Juan", "tecnico@teqmed.cl", CodigoRol.TECNICO, true, setOf("REGISTRAR_TRASLADO")) }

        vm.cerrarSesion()
        assertNull(vm.uiState.value.usuarioAutenticado)
        assertEquals("", vm.uiState.value.email)
        assertEquals("", vm.uiState.value.clave)
        verify { sessionManager.cerrarSesion() }
    }

    @Test
    fun loginManejaFormularioInvalidoCredencialesErroneasCuentaInactivaYExcepcion() = runTest {
        val usuarioDao = mockk<UsuarioDao>()
        val rolDao = mockk<RolDao>()
        val rolPermisoDao = mockk<RolPermisoDao>()
        val sessionManager = mockk<SessionManager>(relaxed = true)

        val vm = AuthViewModel(usuarioDao, rolDao, rolPermisoDao, sessionManager)
        // Formulario vacio
        vm.iniciarSesion()
        assertNotNull(vm.uiState.value.emailError)
        assertNotNull(vm.uiState.value.claveError)

        // Credenciales incorrectas
        coEvery { usuarioDao.autenticar("bad@teqmed.cl", "123456") } returns null
        vm.onEmailChange("bad@teqmed.cl")
        vm.onClaveChange("123456")
        vm.iniciarSesion()
        assertEquals("Correo o contraseña incorrectos", vm.uiState.value.errorGeneral)

        // Cuenta inactiva
        val inactivo = UsuarioEntity(2L, "22222222-2", "Inactivo", "inactivo@teqmed.cl", "123456", 3L, activo = false)
        coEvery { usuarioDao.autenticar("inactivo@teqmed.cl", "123456") } returns inactivo
        vm.onEmailChange("inactivo@teqmed.cl")
        vm.onClaveChange("123456")
        vm.iniciarSesion()
        assertNotNull(vm.uiState.value.errorGeneral)

        // Excepcion inesperada en BD
        coEvery { usuarioDao.autenticar("err@teqmed.cl", "123456") } throws RuntimeException("DB lock")
        vm.onEmailChange("err@teqmed.cl")
        vm.onClaveChange("123456")
        vm.iniciarSesion()
        assertNotNull(vm.uiState.value.errorGeneral)
    }

    @Test
    fun loginRemotoMandaSobreRoomYSinRedUsaRoom() = runTest {
        val usuarioDao = mockk<UsuarioDao>()
        val rolDao = mockk<RolDao>()
        val rolPermisoDao = mockk<RolPermisoDao>()
        val sessionManager = mockk<SessionManager>(relaxed = true)
        val repo = mockk<UsuarioRepository>()

        val user = UsuarioEntity(1L, "33333333-3", "Juan", "tecnico@teqmed.cl", "tecnico123", 3L, activo = true)
        coEvery { usuarioDao.autenticar("tecnico@teqmed.cl", "tecnico123") } returns user
        coEvery { rolDao.obtenerPorId(3L) } returns RolEntity(3L, "TECNICO", "Técnico")
        coEvery { rolPermisoDao.obtenerCodigosPermisosDeRol(3L) } returns emptyList()

        val vm = AuthViewModel(usuarioDao, rolDao, rolPermisoDao, sessionManager, repo)
        vm.onEmailChange("tecnico@teqmed.cl")
        vm.onClaveChange("tecnico123")

        // El servidor rechaza la clave: no entra aunque Room la tenga guardada
        coEvery { repo.loginRemoto(any(), any()) } returns ResultadoLoginRemoto.CREDENCIALES_INVALIDAS
        vm.iniciarSesion()
        assertNull(vm.uiState.value.usuarioAutenticado)
        assertEquals("Correo o contraseña incorrectos", vm.uiState.value.errorGeneral)

        // Cuenta desactivada en el servidor
        coEvery { repo.loginRemoto(any(), any()) } returns ResultadoLoginRemoto.CUENTA_INACTIVA
        vm.iniciarSesion()
        assertNull(vm.uiState.value.usuarioAutenticado)

        // Sin red: se valida contra Room (modo offline en terreno)
        coEvery { repo.loginRemoto(any(), any()) } returns ResultadoLoginRemoto.SIN_CONEXION
        vm.iniciarSesion()
        assertNotNull(vm.uiState.value.usuarioAutenticado)
    }
}
