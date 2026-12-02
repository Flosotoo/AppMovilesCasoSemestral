package com.example.teqmed.data.remote

import com.example.teqmed.data.local.ParametroSistemaDao
import com.example.teqmed.data.remote.dto.ParametroDto
import com.example.teqmed.data.repository.TarifaCombustibleRepository
import com.example.teqmed.ui.admin.ParametrosAdminViewModel
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class MindicadorRetrofitTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(testDispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    @Test
    fun clienteServidorDevuelvePrecioEnClpSinUsarElDolar() = runTest {
        val api = mockk<MaestrosApiService>()
        coEvery { api.listarParametros() } returns listOf(
            ParametroDto(tipo = "UMBRAL_DESVIACION_PORCENTAJE", valor = 10.0),
            ParametroDto(tipo = "PRECIO_COMBUSTIBLE_LITRO_CNE", valor = 1285.0, fuenteReferencia = "Ajuste Manual Administrador")
        )

        val precio = ClienteTarifaServidor(api).consultarPrecioOnline("PRECIO_COMBUSTIBLE_LITRO_CNE")

        // El precio llega tal cual en pesos chilenos por litro
        assertEquals(1285.0, precio, 0.01)
    }

    @Test(expected = IOException::class)
    fun clienteServidorLanzaIOExceptionSiNoHayPrecio() = runTest {
        val api = mockk<MaestrosApiService>()
        coEvery { api.listarParametros() } returns emptyList()

        ClienteTarifaServidor(api).consultarPrecioOnline("PRECIO_COMBUSTIBLE_LITRO_CNE")
    }

    @Test(expected = IOException::class)
    fun clienteServidorLanzaIOExceptionSinConexion() = runTest {
        val api = mockk<MaestrosApiService>()
        coEvery { api.listarParametros() } throws IOException("ms-flota-destinos offline")

        ClienteTarifaServidor(api).consultarPrecioOnline("PRECIO_COMBUSTIBLE_LITRO_CNE")
    }

    @Test
    fun consultarIndicadoresExternosActualizaUiStateSinEscribirEnRoom() = runTest {
        val dao = mockk<ParametroSistemaDao>(relaxed = true)
        coEvery { dao.obtenerPorTipo(any()) } returns null
        val tarifaRepo = mockk<TarifaCombustibleRepository>(relaxed = true)
        val service = mockk<TipoCambioRetrofitService>()
        coEvery { service.consultarTiposDeCambio() } returns ExchangeRateResponseDto(
            result = "success",
            timeLastUpdateUtc = "Sat, 28 Nov 2026",
            rates = mapOf("CLP" to 1000.0, "EUR" to 0.9, "BRL" to 5.0)
        )

        val vm = ParametrosAdminViewModel(
            parametroDao = dao,
            tarifaRepo = tarifaRepo,
            tipoCambioService = service
        )
        vm.consultarIndicadoresExternos()

        val indicadores = vm.uiState.value.indicadoresExternos
        assertNotNull(indicadores)
        assertEquals(1000.0, indicadores!!.dolarClp, 0.01)
        assertEquals(1000.0 / 0.9, indicadores.euroClp, 0.01)
        assertEquals(200.0, indicadores.realClp, 0.01)

        // Verifica aislamiento estricto IE 3.1.4: no inserta ni actualiza Room al leer API externa
        coVerify(exactly = 0) { dao.insertar(any()) }
        coVerify(exactly = 0) { dao.actualizar(any()) }
    }

    @Test
    fun retrofitClient_exponeServiciosConfiguradosParaApiExternaYMicroservicios() {
        assertNotNull(RetrofitClient.tipoCambioService)
        assertNotNull(RetrofitClient.usuariosApi)
        assertNotNull(RetrofitClient.maestrosApi)
        assertNotNull(RetrofitClient.trasladosApi)
    }
}
