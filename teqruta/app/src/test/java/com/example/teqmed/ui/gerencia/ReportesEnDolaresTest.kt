package com.example.teqmed.ui.gerencia

import com.example.teqmed.data.local.DestinoDao
import com.example.teqmed.data.local.DestinoEntity
import com.example.teqmed.data.local.TrasladoDao
import com.example.teqmed.data.local.TrasladoEntity
import com.example.teqmed.data.local.UsuarioDao
import com.example.teqmed.data.local.VehiculoDao
import com.example.teqmed.data.remote.ExchangeRateResponseDto
import com.example.teqmed.data.remote.TipoCambioRetrofitService
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** El reporte de gerencia muestra el costo total tambien en dolares (API externa open.er-api.com). */
@OptIn(ExperimentalCoroutinesApi::class)
class ReportesEnDolaresTest {

    @Before
    fun setUp() { Dispatchers.setMain(UnconfinedTestDispatcher()) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun viewModel(api: TipoCambioRetrofitService?): ReportesGerenciaViewModel {
        val trasladoDao = mockk<TrasladoDao>()
        val destinoDao = mockk<DestinoDao>()
        val usuarioDao = mockk<UsuarioDao>()
        val vehiculoDao = mockk<VehiculoDao>()
        coEvery { trasladoDao.obtenerParaReportes(any(), any()) } returns listOf(
            TrasladoEntity(id = "t", tecnicoId = 3, vehiculoPatente = "AB", destinoId = 1, timestampInicio = System.currentTimeMillis(),
                odometroInicial = 0.0, odometroFinal = 30.0, costoTotal = 95000.0, estado = "VALIDADO")
        )
        every { destinoDao.obtenerTodos() } returns flowOf(listOf(DestinoEntity(1, "Hospital", "Cliente", "HOSPITAL", "Talca", 30.0)))
        every { usuarioDao.obtenerTodos() } returns flowOf(emptyList())
        every { vehiculoDao.obtenerTodos() } returns flowOf(emptyList())
        return ReportesGerenciaViewModel(trasladoDao, destinoDao, usuarioDao, vehiculoDao, api)
    }

    @Test
    fun conLaApiExterna_muestraElTotalEnDolares() {
        val api = mockk<TipoCambioRetrofitService>()
        coEvery { api.consultarTiposDeCambio() } returns ExchangeRateResponseDto("success", "hoy", mapOf("CLP" to 950.0))

        val estado = viewModel(api).uiState.value

        assertEquals(950.0, estado.dolarClp!!, 0.001)
        assertEquals(100.0, estado.costoTotalUsd!!, 0.001)
    }

    @Test
    fun sinConexionOSinTasaClp_quedaEnPesosConAviso() {
        val sinRed = mockk<TipoCambioRetrofitService>()
        coEvery { sinRed.consultarTiposDeCambio() } throws IOException("offline")
        val offline = viewModel(sinRed).uiState.value
        assertNull(offline.costoTotalUsd)
        assertTrue(offline.errorDolar!!.contains("sin conexión"))

        val sinClp = mockk<TipoCambioRetrofitService>()
        coEvery { sinClp.consultarTiposDeCambio() } returns ExchangeRateResponseDto("success", "hoy", mapOf("EUR" to 0.9))
        assertTrue(viewModel(sinClp).uiState.value.errorDolar!!.contains("CLP"))

        // Sin servicio configurado no se consulta nada
        assertNull(viewModel(null).uiState.value.errorDolar)
    }

    @Test
    fun siFalloAlIniciar_recargarReintentaYActualizaElDolar() {
        val api = mockk<TipoCambioRetrofitService>()
        coEvery { api.consultarTiposDeCambio() } throws IOException("offline") andThen
            ExchangeRateResponseDto("success", "hoy", mapOf("CLP" to 950.0))

        val vm = viewModel(api)
        assertNull(vm.uiState.value.dolarClp)
        assertNotNull(vm.uiState.value.errorDolar)

        vm.recargar()

        val estado = vm.uiState.value
        assertEquals(950.0, estado.dolarClp!!, 0.001)
        assertEquals(100.0, estado.costoTotalUsd!!, 0.001)
        assertNull(estado.errorDolar)
    }

    @Test
    fun siYaTieneDolar_recargarNoVuelveAConsultarApi() {
        val api = mockk<TipoCambioRetrofitService>()
        coEvery { api.consultarTiposDeCambio() } returns ExchangeRateResponseDto("success", "hoy", mapOf("CLP" to 950.0))

        val vm = viewModel(api)
        vm.recargar()

        coVerify(exactly = 1) { api.consultarTiposDeCambio() }
    }
}
