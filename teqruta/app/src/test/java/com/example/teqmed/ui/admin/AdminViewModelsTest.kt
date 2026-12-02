package com.example.teqmed.ui.admin

import com.example.teqmed.data.local.DestinoDao
import com.example.teqmed.data.local.DestinoEntity
import com.example.teqmed.data.local.ParametroSistemaDao
import com.example.teqmed.data.local.ParametroSistemaEntity
import com.example.teqmed.data.local.RolDao
import com.example.teqmed.data.local.RolEntity
import com.example.teqmed.data.local.UsuarioDao
import com.example.teqmed.data.local.UsuarioEntity
import com.example.teqmed.data.local.VehiculoDao
import com.example.teqmed.data.local.VehiculoEntity
import com.example.teqmed.data.remote.ExchangeRateResponseDto
import com.example.teqmed.data.remote.TipoCambioRetrofitService
import com.example.teqmed.data.repository.MaestroRepository
import com.example.teqmed.data.repository.TarifaCombustibleRepository
import com.example.teqmed.data.repository.UsuarioRepository
import com.example.teqmed.domain.model.FuenteTarifa
import com.example.teqmed.domain.model.ResultadoTarifa
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AdminViewModelsTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(testDispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun destinosAdminViewModel_creaEditaYCambiaEstadoConRepo() = runTest {
        val dao = mockk<DestinoDao>(relaxed = true)
        val repo = mockk<MaestroRepository>(relaxed = true)
        every { dao.obtenerTodos() } returns flowOf(emptyList())

        val vm = DestinosAdminViewModel(dao, repo)
        vm.abrirDialogoCrear()
        vm.guardarNuevoDestino() // invalido
        assertNotNull(vm.uiState.value.formulario.nombreInstitucionError)

        vm.onFormInstitucionChange("Clínica Biobío")
        vm.onFormClienteChange("Banmédica")
        vm.onFormComunaChange("Talcahuano")
        vm.onFormTipoChange("CLINICA")
        vm.onFormDistanciaChange("14.5")
        vm.guardarNuevoDestino()
        coVerify { repo.crearDestino(match { it.nombreInstitucion == "Clínica Biobío" }) }
        assertFalse(vm.uiState.value.mostrandoDialogoCrear)

        val d = DestinoEntity(5L, "Clínica Biobío", "Banmédica", "CLINICA", "Talcahuano", 14.5)
        vm.cambiarEstadoActivo(5L, false)
        coVerify { repo.cambiarEstadoDestino(5L, false) }

        vm.abrirDialogoEditar(d)
        vm.onFormDistanciaChange("15.0")
        vm.guardarNuevoDestino()
        coVerify { repo.editarDestino(match { it.id == 5L && it.distanciaOficialKm == 15.0 }) }

        // Sin servidor el destino nuevo no se crea y se informa al usuario
        coEvery { repo.crearDestino(any()) } throws IOException("offline")
        vm.abrirDialogoCrear()
        vm.onFormInstitucionChange("Clínica Sur")
        vm.onFormClienteChange("Banmédica")
        vm.onFormComunaChange("Coronel")
        vm.onFormTipoChange("CLINICA")
        vm.onFormDistanciaChange("20.0")
        vm.guardarNuevoDestino()
        assertTrue(vm.uiState.value.errorGeneral!!.contains("conexión"))
        vm.cerrarDialogoCrear()
    }

    @Test
    fun vehiculosAdminViewModel_creaEditaYCambiaEstado() = runTest {
        val dao = mockk<VehiculoDao>(relaxed = true)
        val repo = mockk<MaestroRepository>(relaxed = true)
        every { dao.obtenerTodos() } returns flowOf(emptyList())

        val vm = VehiculosAdminViewModel(dao, repo)
        vm.abrirDialogoCrear()
        vm.guardarNuevoVehiculo() // invalido
        assertNotNull(vm.uiState.value.formulario.patenteError)

        vm.onFormPatenteChange("ABCD12")
        vm.onFormMarcaChange("Toyota")
        vm.onFormModeloChange("Hilux")
        vm.onFormPropiedadChange("EMPRESA")
        vm.onFormCombustibleChange("DIESEL")
        vm.onFormRendimientoChange("12.5")
        vm.guardarNuevoVehiculo()
        coVerify { repo.crearVehiculo(match { it.patente == "ABCD12" }) }

        val v = VehiculoEntity("ABCD12", "Toyota", "Hilux", "EMPRESA", "DIESEL", 12.5)
        vm.abrirDialogoEditar(v)
        vm.onFormModeloChange("Hilux 2.8")
        vm.guardarNuevoVehiculo()
        coVerify { repo.editarVehiculo(match { it.modelo == "Hilux 2.8" }) }

        vm.cambiarEstadoActivo("ABCD12", false)
        coVerify { repo.cambiarEstadoVehiculo("ABCD12", false) }
        vm.cerrarDialogoCrear()
    }

    @Test
    fun usuariosAdminViewModel_validaDuplicadosCreaYCambiaEstado() = runTest {
        val uDao = mockk<UsuarioDao>(relaxed = true)
        val rDao = mockk<RolDao>(relaxed = true)
        val uRepo = mockk<UsuarioRepository>(relaxed = true)
        every { uDao.obtenerTodos() } returns flowOf(emptyList())
        every { rDao.obtenerTodos() } returns flowOf(listOf(RolEntity(3L, "TECNICO", "Técnico")))

        val vm = UsuariosAdminViewModel(uDao, rDao, uRepo)
        vm.abrirDialogoCrear()
        vm.guardarNuevoUsuario() // invalido
        assertNotNull(vm.uiState.value.formulario.rutError)

        vm.onFormRutChange("12345678-9")
        vm.onFormNombreChange("Luis Terreno")
        vm.onFormEmailChange("luis@teqmed.cl")
        vm.onFormClaveChange("luis123")
        vm.onFormRolChange(3L)

        // RUT duplicado
        coEvery { uDao.obtenerPorRut("12345678-9") } returns UsuarioEntity(9L, "12345678-9", "Otro", "otro@teqmed.cl", "x", 3L)
        vm.guardarNuevoUsuario()
        assertNotNull(vm.uiState.value.formulario.rutError)

        // Email duplicado
        coEvery { uDao.obtenerPorRut("12345678-9") } returns null
        coEvery { uDao.obtenerPorEmail("luis@teqmed.cl") } returns UsuarioEntity(9L, "99999999-9", "Otro", "luis@teqmed.cl", "x", 3L)
        vm.guardarNuevoUsuario()
        assertNotNull(vm.uiState.value.formulario.emailError)

        // Creacion exitosa
        coEvery { uDao.obtenerPorEmail("luis@teqmed.cl") } returns null
        vm.guardarNuevoUsuario()
        coVerify { uRepo.crearUsuario(match { it.email == "luis@teqmed.cl" }) }

        vm.cambiarEstadoActivo(9L, false)
        coVerify { uRepo.cambiarEstado(9L, false) }
        vm.cerrarDialogoCrear()
    }

    @Test
    fun parametrosAdminViewModel_guardaSincronizaCneYConsultaApiExternaConFallo() = runTest {
        val pDao = mockk<ParametroSistemaDao>(relaxed = true)
        val tarifaRepo = mockk<TarifaCombustibleRepository>(relaxed = true)
        val tipoCambio = mockk<TipoCambioRetrofitService>()
        val maestroRepo = mockk<MaestroRepository>(relaxed = true)

        coEvery { pDao.obtenerPorTipo("PRECIO_COMBUSTIBLE_LITRO_CNE") } returns ParametroSistemaEntity(1L, "PRECIO_COMBUSTIBLE_LITRO_CNE", 1240.0, "CNE")
        coEvery { pDao.obtenerPorTipo("PRECIO_LITRO_GASOLINA_95") } returns ParametroSistemaEntity(4L, "PRECIO_LITRO_GASOLINA_95", 1290.0, "CNE")
        coEvery { pDao.obtenerPorTipo("PRECIO_LITRO_GASOLINA_97") } returns ParametroSistemaEntity(5L, "PRECIO_LITRO_GASOLINA_97", 1340.0, "CNE")
        coEvery { pDao.obtenerPorTipo("PRECIO_LITRO_DIESEL") } returns ParametroSistemaEntity(6L, "PRECIO_LITRO_DIESEL", 1010.0, "CNE")
        coEvery { pDao.obtenerPorTipo("UMBRAL_DESVIACION_PORCENTAJE") } returns ParametroSistemaEntity(2L, "UMBRAL_DESVIACION_PORCENTAJE", 10.0, "TEQMED")
        coEvery { pDao.obtenerPorTipo("UMBRAL_DESVIACION_KM_ABSOLUTO") } returns ParametroSistemaEntity(3L, "UMBRAL_DESVIACION_KM_ABSOLUTO", 5.0, "TEQMED")

        val vm = ParametrosAdminViewModel(pDao, tarifaRepo, tipoCambio, maestroRepo)
        assertEquals("1240", vm.uiState.value.precioLitro)

        // Valores invalidos
        vm.onPrecioLitroChange("0")
        vm.onUmbralPctChange("200")
        vm.onUmbralKmChange("-1")
        vm.guardarParametros()
        assertNotNull(vm.uiState.value.precioLitroError)

        // Guardado valido -> delega a maestroRepo
        vm.onPrecioLitroChange("1300")
        vm.onUmbralPctChange("12.0")
        vm.onUmbralKmChange("6.0")
        vm.guardarParametros()
        coVerify(exactly = 6) { maestroRepo.actualizarParametro(any(), any(), any()) } // 4 precios + 2 umbrales
        assertNotNull(vm.uiState.value.mensajeExito)

        // Sincronizar CNE exito y fallo
        coEvery { tarifaRepo.sincronizarConCneOnline() } returns ResultadoTarifa(1295.0, FuenteTarifa.ONLINE)
        vm.sincronizarConCneOnline()
        assertEquals("1295", vm.uiState.value.precioLitro)

        coEvery { tarifaRepo.sincronizarConCneOnline() } throws IOException("offline")
        vm.sincronizarConCneOnline()
        assertNotNull(vm.uiState.value.errorGeneral)

        // API Externa respuesta vacia y error de red
        coEvery { tipoCambio.consultarTiposDeCambio() } returns ExchangeRateResponseDto("success", null, emptyMap())
        vm.consultarIndicadoresExternos()
        assertNotNull(vm.uiState.value.errorApiExterna)

        coEvery { tipoCambio.consultarTiposDeCambio() } throws IOException("timeout")
        vm.consultarIndicadoresExternos()
        assertTrue(vm.uiState.value.errorApiExterna!!.contains("API externa"))
    }
}
