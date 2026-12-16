package com.example.teqmed.ui.trip

import com.example.teqmed.data.local.DestinoDao
import com.example.teqmed.data.local.DestinoEntity
import com.example.teqmed.data.local.ParametroSistemaDao
import com.example.teqmed.data.local.ParametroSistemaEntity
import com.example.teqmed.data.local.PeajeDao
import com.example.teqmed.data.local.TrasladoDao
import com.example.teqmed.data.local.TrasladoEntity
import com.example.teqmed.data.local.VehiculoDao
import com.example.teqmed.data.local.VehiculoEntity
import com.example.teqmed.data.repository.TarifaCombustibleRepository
import com.example.teqmed.data.repository.TrasladoRepository
import com.example.teqmed.domain.model.FuenteTarifa
import com.example.teqmed.domain.model.PropiedadVehiculo
import com.example.teqmed.domain.model.ResultadoTarifa
import com.example.teqmed.domain.model.SentidoTraslado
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TripViewModelsTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(testDispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun inicioTrasladoViewModel_validaCamposYRegistraConSincronizacion() = runTest {
        val destinoDao = mockk<DestinoDao>()
        val vehiculoDao = mockk<VehiculoDao>()
        val trasladoDao = mockk<TrasladoDao>(relaxed = true)
        val trasladoRepo = mockk<TrasladoRepository>(relaxed = true)

        every { destinoDao.obtenerActivos() } returns flowOf(listOf(DestinoEntity(1L, "HGGB", "SSC", "HOSPITAL", "Concepción", 5.2)))
        every { vehiculoDao.obtenerActivos() } returns flowOf(listOf(VehiculoEntity("KJTR45", "Toyota", "Hilux", "EMPRESA", "DIESEL", 12.0)))

        val vm = InicioTrasladoViewModel(destinoDao, vehiculoDao, trasladoDao, 3L, trasladoRepo)
        assertEquals(1, vm.uiState.value.destinosDisponibles.size)

        vm.iniciarTraslado() // invalido
        assertNotNull(vm.uiState.value.destinoError)

        vm.onSentidoChange(SentidoTraslado.RETORNO)
        vm.onDestinoChange(1L)
        vm.onVehiculoChange("KJTR45")
        vm.onUbicacionCapturada(-36.82, -73.04)

        // Ya tiene un traslado en curso: no deja iniciar otro
        coEvery { trasladoDao.obtenerTrasladoEnCurso(3L) } returns TrasladoEntity("t-0", 3L, "KJTR45", 1L, "IDA", 500L, odometroInicial = 14000.0)
        vm.onOdometroChange("15000")
        vm.iniciarTraslado()
        assertNull(vm.uiState.value.trasladoIniciadoId)
        assertNotNull(vm.uiState.value.errorGeneral)

        // Odometro menor al ultimo registrado para el vehiculo
        coEvery { trasladoDao.obtenerTrasladoEnCurso(3L) } returns null
        coEvery { trasladoDao.obtenerUltimoOdometro("KJTR45") } returns 14500.0
        vm.onOdometroChange("14000")
        vm.iniciarTraslado()
        assertNull(vm.uiState.value.trasladoIniciadoId)
        assertNotNull(vm.uiState.value.odometroInicialError)

        // Datos correctos
        vm.onOdometroChange("15000")
        vm.iniciarTraslado()

        assertNotNull(vm.uiState.value.trasladoIniciadoId)
        coVerify { trasladoDao.insertar(match { it.vehiculoPatente == "KJTR45" && it.sentido == "RETORNO" }) }
        coVerify { trasladoRepo.sincronizarTraslado(any(), emptyList()) }
    }

    @Test
    fun cierreTrasladoViewModel_calculaPersistePeajesYSincroniza() = runTest {
        val tarifaRepo = mockk<TarifaCombustibleRepository>()
        val paramDao = mockk<ParametroSistemaDao>()
        val trasladoDao = mockk<TrasladoDao>(relaxed = true)
        val peajeDao = mockk<PeajeDao>(relaxed = true)
        val trasladoRepo = mockk<TrasladoRepository>(relaxed = true)

        val enCurso = TrasladoEntity("t-1", 3L, "KJTR45", 1L, "IDA", 1000L, odometroInicial = 1000.0)
        // El vehiculo es diesel: debe pedir el precio del diesel, no el de la gasolina
        coEvery { tarifaRepo.obtenerPrecioLitroVigente("PRECIO_LITRO_DIESEL") } returns ResultadoTarifa(1010.0, FuenteTarifa.ONLINE)
        coEvery { paramDao.obtenerPorTipo("UMBRAL_DESVIACION_PORCENTAJE") } returns ParametroSistemaEntity(2L, "UMBRAL_DESVIACION_PORCENTAJE", 10.0)
        coEvery { paramDao.obtenerPorTipo("UMBRAL_DESVIACION_KM_ABSOLUTO") } returns ParametroSistemaEntity(3L, "UMBRAL_DESVIACION_KM_ABSOLUTO", 5.0)
        coEvery { trasladoDao.obtenerPorId("t-1") } returns enCurso

        val vm = CierreTrasladoViewModel(
            trasladoId = "t-1",
            odometroInicial = 1000.0,
            distanciaOficialKm = 100.0,
            propiedadVehiculo = PropiedadVehiculo.EMPRESA,
            rendimientoKmL = 12.0,
            tarifaRepo = tarifaRepo,
            parametroDao = paramDao,
            trasladoDao = trasladoDao,
            peajeDao = peajeDao,
            trasladoRepo = trasladoRepo,
            tipoCombustible = "DIESEL"
        )

        vm.onOdometroFinalChange("1100")
        vm.onUbicacionGpsCapturada(-36.60, -72.10)
        vm.agregarPeaje()
        val peajeId = vm.uiState.value.peajes.first().id
        vm.onMontoPeajeChange(peajeId, "2500")
        vm.onFotoPeajeCapturada(peajeId, "file://peaje.jpg")
        vm.cerrarTraslado()

        assertTrue(vm.uiState.value.trasladoCerradoExitoso)
        // 100 km / 12 km/L * 1010 CLP/L + 2500 de peaje; tarifa por km = 1010 / 12
        coVerify {
            trasladoDao.actualizar(match {
                it.estado == "FINALIZADO" && it.montoPeajes == 2500 &&
                    it.precioLitroAplicado == 1010.0 &&
                    kotlin.math.abs((it.costoTotal ?: 0.0) - (100.0 / 12.0 * 1010.0 + 2500)) < 0.01 &&
                    kotlin.math.abs((it.tarifaKmAplicada ?: 0.0) - 1010.0 / 12.0) < 0.01
            })
        }
        coVerify { peajeDao.insertarTodos(match { it.size == 1 && it.first().monto == 2500 }) }
        coVerify { trasladoRepo.sincronizarTraslado(any(), any()) }
    }

    @Test
    fun reiniciarFormularioLimpiaCamposYTrasladoIniciadoConservandoCatalogos() = runTest {
        val destinoDao = mockk<DestinoDao>()
        val vehiculoDao = mockk<VehiculoDao>()
        val trasladoDao = mockk<TrasladoDao>()
        val destino = DestinoEntity(1L, "Hospital", "Cliente", "HOSPITAL", "Concepción", 15.0)
        val vehiculo = VehiculoEntity("BBCC11", "Toyota", "Hilux", "EMPRESA", "DIESEL", 12.0)

        every { destinoDao.obtenerActivos() } returns flowOf(listOf(destino))
        every { vehiculoDao.obtenerActivos() } returns flowOf(listOf(vehiculo))
        coEvery { trasladoDao.obtenerTrasladoEnCurso(3L) } returns null
        coEvery { trasladoDao.obtenerUltimoOdometro("BBCC11") } returns null
        coEvery { trasladoDao.insertar(any()) } returns Unit

        val vm = InicioTrasladoViewModel(destinoDao, vehiculoDao, trasladoDao, tecnicoId = 3L)
        vm.onDestinoChange(1L)
        vm.onVehiculoChange("BBCC11")
        vm.onOdometroChange("12000")
        vm.iniciarTraslado()
        assertNotNull(vm.uiState.value.trasladoIniciadoId)

        vm.reiniciarFormulario()

        val estado = vm.uiState.value
        assertNull(estado.trasladoIniciadoId)
        assertNull(estado.destinoSeleccionadoId)
        assertNull(estado.vehiculoSeleccionadoPatente)
        assertEquals("", estado.odometroInicial)
        assertEquals(1, estado.destinosDisponibles.size)
        assertEquals(1, estado.vehiculosDisponibles.size)
    }
}
