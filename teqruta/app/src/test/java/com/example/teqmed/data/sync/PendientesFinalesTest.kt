package com.example.teqmed.data.sync

import com.example.teqmed.data.local.DestinoDao
import com.example.teqmed.data.local.PeajeDao
import com.example.teqmed.data.local.PeajeEntity
import com.example.teqmed.data.local.TrasladoDao
import com.example.teqmed.data.local.TrasladoEntity
import com.example.teqmed.data.local.UsuarioDao
import com.example.teqmed.data.remote.TrasladosApiService
import com.example.teqmed.data.remote.dto.TrasladoRemotoDto
import com.example.teqmed.data.remote.dto.toRemoteDto
import com.example.teqmed.data.repository.TrasladoRepository
import com.example.teqmed.domain.model.DecisionValidacion
import com.example.teqmed.domain.model.PropiedadVehiculo
import com.example.teqmed.ui.supervisor.JefeHomeViewModel
import com.example.teqmed.ui.trip.CierreTrasladoViewModel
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
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class PendientesFinalesTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() { Dispatchers.setMain(testDispatcher) }

    @After
    fun tearDown() { Dispatchers.resetMain() }

    private fun traslado(estado: String, decision: String? = null) = TrasladoEntity(
        id = "t-1", tecnicoId = 3L, vehiculoPatente = "KJTR45", destinoId = 1L,
        timestampInicio = 1000L, odometroInicial = 100.0, odometroFinal = 130.0,
        estado = estado, decisionResolucion = decision, comentarioResolucion = decision?.let { "Revisar odometro" }
    )

    private fun remoto(estado: String) = TrasladoRemotoDto(
        id = "t-1", tecnicoId = 3L, vehiculoPatente = "KJTR45", destinoId = 1L,
        timestampInicio = 1000L, odometroInicial = 100.0, estado = estado
    )

    @Test
    fun correccionDeObservado_usaElEndpointDeCorreccion() = runTest {
        val api = mockk<TrasladosApiService>()
        val dao = mockk<TrasladoDao>(relaxed = true)
        coEvery { api.corregirTraslado("t-1", any()) } returns remoto("FINALIZADO")

        val resultado = enviarTrasladoAlServidor(api, dao, traslado("FINALIZADO", "OBSERVADO"), emptyList())

        assertEquals(ResultadoEnvio.ENVIADO, resultado)
        coVerify { api.corregirTraslado("t-1", any()) }
        coVerify(exactly = 0) { api.guardarTraslado(any()) }
    }

    @Test
    fun correccionCuandoElJefeYaResolvio_tomaLaVersionDelServidor() = runTest {
        val api = mockk<TrasladosApiService>()
        val dao = mockk<TrasladoDao>(relaxed = true)
        coEvery { api.corregirTraslado(any(), any()) } throws HttpException(Response.error<Any>(409, "".toResponseBody(null)))
        coEvery { api.obtenerTraslado("t-1") } returns remoto("RECHAZADO")

        val resultado = enviarTrasladoAlServidor(api, dao, traslado("FINALIZADO", "OBSERVADO"), emptyList())

        assertEquals(ResultadoEnvio.CONFLICTO, resultado)
        coVerify { dao.actualizar(match { it.estado == "RECHAZADO" }) }
    }

    @Test
    fun fotoComprimidaViajaConElPeaje() {
        val peaje = PeajeEntity(trasladoId = "t-1", monto = 1500, fotoUri = "content://x", fotoBase64 = "QUJD")

        val dto = traslado("FINALIZADO").toRemoteDto(listOf(peaje))

        assertEquals("QUJD", dto.peajes.first().fotoBase64)
    }

    @Test
    fun jefe_veFotosYRecibeAvisoSiQuedaPendienteOSiOtroJefeYaResolvio() = runTest {
        val trasladoDao = mockk<TrasladoDao>(relaxed = true)
        val destinoDao = mockk<DestinoDao>(relaxed = true)
        val usuarioDao = mockk<UsuarioDao>(relaxed = true)
        val peajeDao = mockk<PeajeDao>(relaxed = true)
        val api = mockk<TrasladosApiService>()
        every { trasladoDao.obtenerTodos() } returns flowOf(emptyList())
        every { destinoDao.obtenerTodos() } returns flowOf(emptyList())
        every { usuarioDao.obtenerTodos() } returns flowOf(emptyList())
        coEvery { peajeDao.obtenerPorTraslado("t-1") } returns listOf(PeajeEntity(trasladoId = "t-1", monto = 1500, fotoUri = "", fotoBase64 = "QUJD"))
        val repo = TrasladoRepository(trasladoDao, peajeDao, api, testDispatcher)
        val vm = JefeHomeViewModel(trasladoDao, destinoDao, usuarioDao, jefeId = 2L, trasladoRepo = repo, peajeDao = peajeDao)

        // Al abrir el dialogo se cargan los comprobantes con foto
        vm.abrirDialogoResolucion(traslado("FINALIZADO"))
        assertEquals("QUJD", vm.uiState.value.peajesDelTraslado.single().fotoBase64)

        // Sin red: aviso de que se enviara despues
        coEvery { api.resolverTraslado(any(), any()) } throws IOException("offline")
        vm.resolverTraslado()
        assertTrue(vm.uiState.value.aviso!!.contains("Sin conexión"))
        vm.cerrarAviso()
        assertNull(vm.uiState.value.aviso)

        // Otro jefe ya lo habia resuelto: aviso de conflicto
        coEvery { api.resolverTraslado(any(), any()) } throws HttpException(Response.error<Any>(409, "".toResponseBody(null)))
        coEvery { api.obtenerTraslado("t-1") } returns remoto("VALIDADO")
        vm.abrirDialogoResolucion(traslado("FINALIZADO"))
        vm.onDecisionChange(DecisionValidacion.RECHAZADO)
        vm.onComentarioChange("No corresponde")
        vm.resolverTraslado()
        assertTrue(vm.uiState.value.aviso!!.contains("Otro jefe"))
    }

    @Test
    fun cierreDeUnObservado_seAbreConSusDatosParaCorregir() = runTest {
        val trasladoDao = mockk<TrasladoDao>(relaxed = true)
        val peajeDao = mockk<PeajeDao>(relaxed = true)
        coEvery { trasladoDao.obtenerPorId("t-1") } returns traslado("OBSERVADO", "OBSERVADO")
        coEvery { peajeDao.obtenerPorTraslado("t-1") } returns listOf(PeajeEntity(trasladoId = "t-1", monto = 1500, fotoUri = "content://foto"))

        val vm = CierreTrasladoViewModel(
            trasladoId = "t-1", odometroInicial = 100.0, distanciaOficialKm = 30.0,
            propiedadVehiculo = PropiedadVehiculo.EMPRESA, rendimientoKmL = 12.0,
            trasladoDao = trasladoDao, peajeDao = peajeDao
        )

        val estado = vm.uiState.value
        assertTrue(estado.esCorreccion)
        assertEquals("Revisar odometro", estado.comentarioObservacion)
        assertEquals("130", estado.odometroFinal)
        assertEquals("1500", estado.peajes.single().monto)
    }

    private fun observadoCerrado() = traslado("OBSERVADO", "OBSERVADO").copy(
        timestampFin = 5000L, timestampGpsFin = 5000L, latitudFin = -33.45, longitudFin = -70.66,
        precioLitroAplicado = 1200.0
    )

    @Test
    fun correccion_conservaHoraGpsPrecioYFotoOriginales() = runTest {
        val trasladoDao = mockk<TrasladoDao>(relaxed = true)
        val peajeDao = mockk<PeajeDao>(relaxed = true)
        coEvery { trasladoDao.obtenerPorId("t-1") } returns observadoCerrado()
        // La foto original ya no existe en el cache, pero su version comprimida si
        coEvery { peajeDao.obtenerPorTraslado("t-1") } returns
            listOf(PeajeEntity(trasladoId = "t-1", monto = 1500, fotoUri = "content://foto", fotoBase64 = "QUJD"))

        // Sin tarifaRepo ni parametroDao: si no usara el precio congelado fallaria por "Tarifa no disponible"
        val vm = CierreTrasladoViewModel(
            trasladoId = "t-1", odometroInicial = 100.0, distanciaOficialKm = 30.0,
            propiedadVehiculo = PropiedadVehiculo.EMPRESA, rendimientoKmL = 12.0,
            trasladoDao = trasladoDao, peajeDao = peajeDao
        )
        vm.onUbicacionGpsCapturada(1.0, 1.0) // ubicacion al corregir: se ignora
        vm.onOdometroFinalChange("128")
        vm.cerrarTraslado()

        assertNull(vm.uiState.value.errorGeneral)
        coVerify {
            trasladoDao.actualizar(match {
                it.odometroFinal == 128.0 && it.timestampFin == 5000L && it.timestampGpsFin == 5000L &&
                    it.latitudFin == -33.45 && it.longitudFin == -70.66 &&
                    it.precioLitroAplicado == 1200.0 && it.estado == "FINALIZADO"
            })
        }
        coVerify { peajeDao.insertarTodos(match { it.single().fotoBase64 == "QUJD" }) }
    }

    @Test
    fun correccionRechazadaPorQueElJefeYaResolvio_avisaAlTecnico() = runTest {
        val trasladoDao = mockk<TrasladoDao>(relaxed = true)
        val peajeDao = mockk<PeajeDao>(relaxed = true)
        val api = mockk<TrasladosApiService>()
        // 1a lectura: OBSERVADO (precarga y guardado); tras el 409 queda la version del servidor
        coEvery { trasladoDao.obtenerPorId("t-1") } returnsMany listOf(
            observadoCerrado(), observadoCerrado(), observadoCerrado(),
            observadoCerrado().copy(estado = "FINALIZADO"), traslado("RECHAZADO", "RECHAZADO")
        )
        coEvery { api.corregirTraslado(any(), any()) } throws HttpException(Response.error<Any>(409, "".toResponseBody(null)))
        coEvery { api.obtenerTraslado("t-1") } returns remoto("RECHAZADO")
        val repo = TrasladoRepository(trasladoDao, peajeDao, api, testDispatcher)

        val vm = CierreTrasladoViewModel(
            trasladoId = "t-1", odometroInicial = 100.0, distanciaOficialKm = 30.0,
            propiedadVehiculo = PropiedadVehiculo.EMPRESA, rendimientoKmL = 12.0,
            trasladoDao = trasladoDao, peajeDao = peajeDao, trasladoRepo = repo
        )
        vm.cerrarTraslado()

        assertTrue(vm.uiState.value.avisoConflicto!!.contains("RECHAZADO"))
        assertTrue(!vm.uiState.value.trasladoCerradoExitoso)
        vm.confirmarAvisoConflicto()
        assertTrue(vm.uiState.value.trasladoCerradoExitoso)
    }
}
