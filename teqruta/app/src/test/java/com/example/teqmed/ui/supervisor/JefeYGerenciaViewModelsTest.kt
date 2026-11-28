package com.example.teqmed.ui.supervisor

import com.example.teqmed.data.local.DestinoDao
import com.example.teqmed.data.local.DestinoEntity
import com.example.teqmed.data.local.TrasladoDao
import com.example.teqmed.data.local.TrasladoEntity
import com.example.teqmed.data.local.UsuarioDao
import com.example.teqmed.data.local.UsuarioEntity
import com.example.teqmed.data.local.VehiculoDao
import com.example.teqmed.data.local.VehiculoEntity
import com.example.teqmed.data.repository.TrasladoRepository
import com.example.teqmed.domain.model.CriterioAgrupacion
import com.example.teqmed.domain.model.DecisionValidacion
import com.example.teqmed.ui.gerencia.ReportesGerenciaViewModel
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class JefeYGerenciaViewModelsTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(testDispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun jefeHomeViewModel_filtraValidaYResuelveTrasladoConRepo() = runTest {
        val trasladoDao = mockk<TrasladoDao>(relaxed = true)
        val destinoDao = mockk<DestinoDao>()
        val usuarioDao = mockk<UsuarioDao>()
        val trasladoRepo = mockk<TrasladoRepository>(relaxed = true)

        val pendiente = TrasladoEntity("t-10", 3L, "KJTR45", 1L, "IDA", 1000L, 2000L, 100.0, 200.0, costoTotal = 12000.0, estado = "FINALIZADO")
        val resuelto = pendiente.copy(id = "t-11", estado = "VALIDADO")

        every { trasladoDao.obtenerTodos() } returns flowOf(listOf(pendiente, resuelto))
        every { destinoDao.obtenerTodos() } returns flowOf(listOf(DestinoEntity(1L, "HGGB", "SSC", "HOSPITAL", "Concepción", 5.2)))
        every { usuarioDao.obtenerTodos() } returns flowOf(listOf(UsuarioEntity(3L, "33333333-3", "Juan", "j@t.cl", "x", 3L)))

        val vm = JefeHomeViewModel(trasladoDao, destinoDao, usuarioDao, 2L, trasladoRepo)
        assertEquals(1, vm.uiState.value.trasladosVisibles.size)

        vm.onFiltroPendientesChange(false)
        assertEquals(1, vm.uiState.value.trasladosVisibles.size)

        vm.abrirDialogoResolucion(pendiente)
        vm.onDecisionChange(DecisionValidacion.OBSERVADO)
        vm.resolverTraslado() // comentario obligatorio
        assertNotNull(vm.uiState.value.comentarioError)

        vm.onComentarioChange("Revisar odómetro")
        vm.resolverTraslado()
        coVerify { trasladoRepo.resolverTraslado(match { it.id == "t-10" && it.estado == "OBSERVADO" }) }
        assertNull(vm.uiState.value.trasladoParaResolver)
        vm.cerrarDialogoResolucion()
    }

    @Test
    fun reportesGerenciaViewModel_aplicaPresetsCriteriosYRangoPersonalizado() = runTest {
        val trasladoDao = mockk<TrasladoDao>()
        val destinoDao = mockk<DestinoDao>()
        val usuarioDao = mockk<UsuarioDao>()
        val vehiculoDao = mockk<VehiculoDao>()

        val t = TrasladoEntity("t-20", 3L, "KJTR45", 1L, "IDA", System.currentTimeMillis(), System.currentTimeMillis(), 100.0, 150.0, costoTotal = 8500.0, estado = "VALIDADO")
        coEvery { trasladoDao.obtenerParaReportes(any(), any()) } returns listOf(t)
        every { destinoDao.obtenerTodos() } returns flowOf(listOf(DestinoEntity(1L, "HGGB", "SSC", "HOSPITAL", "Concepción", 5.2)))
        every { usuarioDao.obtenerTodos() } returns flowOf(listOf(UsuarioEntity(3L, "33333333-3", "Juan", "j@t.cl", "x", 3L)))
        every { vehiculoDao.obtenerTodos() } returns flowOf(listOf(VehiculoEntity("KJTR45", "Toyota", "Hilux", "EMPRESA", "DIESEL", 12.0)))

        val vm = ReportesGerenciaViewModel(trasladoDao, destinoDao, usuarioDao, vehiculoDao)
        assertNotNull(vm.uiState.value.resumen)

        vm.aplicarPreset("Hoy")
        vm.aplicarPreset("Últimos 7 días")
        vm.aplicarPreset("Todo")
        vm.seleccionarCriterio(CriterioAgrupacion.POR_TECNICO)
        vm.seleccionarCriterio(CriterioAgrupacion.POR_VEHICULO)
        assertEquals(CriterioAgrupacion.POR_VEHICULO, vm.uiState.value.criterio)

        // Rango invalido y rango valido
        vm.actualizarRango(5000L, 1000L)
        assertNotNull(vm.uiState.value.errorMensaje)

        vm.actualizarRango(1000L, 5000L)
        assertNull(vm.uiState.value.errorMensaje)
        assertEquals("Personalizado", vm.uiState.value.presetSeleccionado)
    }
}
