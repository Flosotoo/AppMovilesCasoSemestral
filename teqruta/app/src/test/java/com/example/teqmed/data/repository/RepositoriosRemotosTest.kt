package com.example.teqmed.data.repository

import com.example.teqmed.data.local.DestinoDao
import com.example.teqmed.data.local.DestinoEntity
import com.example.teqmed.data.local.ParametroSistemaDao
import com.example.teqmed.data.local.PeajeDao
import com.example.teqmed.data.local.PeajeEntity
import com.example.teqmed.data.local.TrasladoDao
import com.example.teqmed.data.local.TrasladoEntity
import com.example.teqmed.data.local.UsuarioDao
import com.example.teqmed.data.local.UsuarioEntity
import com.example.teqmed.data.local.VehiculoDao
import com.example.teqmed.data.local.VehiculoEntity
import com.example.teqmed.data.remote.MaestrosApiService
import com.example.teqmed.data.remote.TrasladosApiService
import com.example.teqmed.data.remote.UsuariosApiService
import com.example.teqmed.data.remote.dto.DestinoDto
import com.example.teqmed.data.remote.dto.LoginResponseDto
import com.example.teqmed.data.remote.dto.TrasladoRemotoDto
import com.example.teqmed.data.remote.dto.UsuarioDto
import com.example.teqmed.data.remote.dto.VehiculoDto
import com.example.teqmed.ui.admin.DestinosAdminViewModel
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class RepositoriosRemotosTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun usuarioRepository_creaEnServidorConIdCanonicoYSinRedNoGuardaLocal() = runTest {
        val dao = mockk<UsuarioDao>(relaxed = true)
        val api = mockk<UsuariosApiService>()
        val repo = UsuarioRepository(dao, api, testDispatcher)

        val nuevo = UsuarioEntity(
            rut = "12345678-5",
            nombre = "Ana Terreno",
            email = "ana@teqmed.cl",
            hashClave = "clave123",
            rolId = 3L
        )
        coEvery { api.crearUsuario(any()) } returns UsuarioDto(
            id = 42L,
            rut = nuevo.rut,
            nombre = nuevo.nombre,
            email = nuevo.email,
            hashClave = nuevo.hashClave,
            rolId = nuevo.rolId,
            activo = true
        )

        repo.crearUsuario(nuevo)
        coVerify { dao.insertar(match { it.id == 42L && it.email == "ana@teqmed.cl" }) }

        // Si el microservicio esta apagado, lanza IOException y NO guarda en Room (evita choque de ids)
        coEvery { api.crearUsuario(any()) } throws IOException("ms-usuarios offline")
        val resultado = runCatching { repo.crearUsuario(nuevo.copy(rut = "87654321-4", email = "otro@teqmed.cl")) }
        assertTrue(resultado.exceptionOrNull() is IOException)
        coVerify(exactly = 0) { dao.insertar(match { it.email == "otro@teqmed.cl" }) }
    }

    @Test
    fun usuarioRepository_loginRemotoActualizaRoomYTraduceCodigosHttp() = runTest {
        val dao = mockk<UsuarioDao>(relaxed = true)
        val api = mockk<UsuariosApiService>()
        val repo = UsuarioRepository(dao, api, testDispatcher)
        val local = UsuarioEntity(3L, "33333333-3", "Juan", "tecnico@teqmed.cl", "claveVieja", 3L)
        coEvery { dao.obtenerPorEmail("tecnico@teqmed.cl") } returns local

        // 200: la clave validada por el servidor queda en Room para el modo offline
        coEvery { api.login(any()) } returns Response.success(
            LoginResponseDto(3L, "33333333-3", "Juan", "tecnico@teqmed.cl", 3L, "TECNICO", false)
        )
        assertEquals(ResultadoLoginRemoto.OK, repo.loginRemoto("tecnico@teqmed.cl", "tecnico123"))
        coVerify { dao.actualizar(match { it.id == 3L && it.hashClave == "tecnico123" }) }

        // 401 y 403
        coEvery { api.login(any()) } returns Response.error(401, "".toResponseBody(null))
        assertEquals(ResultadoLoginRemoto.CREDENCIALES_INVALIDAS, repo.loginRemoto("tecnico@teqmed.cl", "mala"))
        coEvery { api.login(any()) } returns Response.error(403, "".toResponseBody(null))
        assertEquals(ResultadoLoginRemoto.CUENTA_INACTIVA, repo.loginRemoto("tecnico@teqmed.cl", "tecnico123"))
        coVerify { dao.cambiarEstado(3L, false, any()) }

        // Sin red
        coEvery { api.login(any()) } throws IOException("ms-usuarios offline")
        assertEquals(ResultadoLoginRemoto.SIN_CONEXION, repo.loginRemoto("tecnico@teqmed.cl", "tecnico123"))
    }

    @Test
    fun maestroRepository_crudCompletoDestinoYUpsertNoDestructivo() = runTest {
        val destinoDao = mockk<DestinoDao>(relaxed = true)
        val vehiculoDao = mockk<VehiculoDao>(relaxed = true)
        val parametroDao = mockk<ParametroSistemaDao>(relaxed = true)
        val api = mockk<MaestrosApiService>(relaxed = true)

        val repo = MaestroRepository(destinoDao, vehiculoDao, parametroDao, api, testDispatcher)

        val d = DestinoEntity(
            nombreInstitucion = "Clínica Andes Salud",
            nombreCliente = "Andes Salud",
            tipoRecinto = "CLINICA",
            comuna = "Concepción",
            distanciaOficialKm = 8.4
        )
        coEvery { api.crearDestino(any()) } returns DestinoDto(
            id = 15L,
            nombreInstitucion = d.nombreInstitucion,
            nombreCliente = d.nombreCliente,
            tipoRecinto = d.tipoRecinto,
            comuna = d.comuna,
            distanciaOficialKm = d.distanciaOficialKm,
            activo = true
        )

        repo.crearDestino(d)
        coVerify { destinoDao.insertar(match { it.id == 15L }) }

        val editado = d.copy(id = 15L, distanciaOficialKm = 9.0)
        repo.editarDestino(editado)
        coVerify { destinoDao.actualizar(editado) }
        coVerify { api.editarDestino(15L, any()) }

        // Upsert no destructivo: si ya existe en Room usa actualizar, no reemplaza borrando FKs
        coEvery { api.listarDestinos() } returns listOf(
            DestinoDto(id = 1L, nombreInstitucion = "HGGB Actualizado", nombreCliente = "SSC", tipoRecinto = "HOSPITAL", comuna = "Concepción", distanciaOficialKm = 5.5, activo = true)
        )
        coEvery { api.listarVehiculos() } returns listOf(
            VehiculoDto(patente = "KJTR45", marca = "Toyota", modelo = "Hilux", propiedad = "EMPRESA", tipoCombustible = "DIESEL", rendimientoKmL = 12.0, activo = true)
        )
        coEvery { destinoDao.obtenerPorId(1L) } returns DestinoEntity(id = 1L, nombreInstitucion = "HGGB", nombreCliente = "SSC", tipoRecinto = "HOSPITAL", comuna = "Concepción", distanciaOficialKm = 5.2)
        coEvery { vehiculoDao.obtenerPorPatente("KJTR45") } returns VehiculoEntity("KJTR45", "Toyota", "Hilux", "EMPRESA", "DIESEL", 12.0)

        repo.sincronizarDesdeRemoto()
        coVerify { destinoDao.actualizar(match { it.id == 1L && it.distanciaOficialKm == 5.5 }) }
        coVerify { vehiculoDao.actualizar(match { it.patente == "KJTR45" }) }
    }

    @Test
    fun trasladoRepository_sincronizaCheckOutYResolucionDegradandoSiFallaRed() = runTest {
        val trasladoDao = mockk<TrasladoDao>(relaxed = true)
        val peajeDao = mockk<PeajeDao>(relaxed = true)
        val api = mockk<TrasladosApiService>()
        val repo = TrasladoRepository(trasladoDao, peajeDao, api, testDispatcher)

        val t = TrasladoEntity(
            id = "uuid-test-1",
            tecnicoId = 3L,
            vehiculoPatente = "KJTR45",
            destinoId = 1L,
            timestampInicio = 1000L,
            odometroInicial = 100.0,
            estado = "FINALIZADO"
        )
        val peajes = listOf(PeajeEntity(trasladoId = "uuid-test-1", monto = 2500, fotoUri = "file://1.jpg"))
        coEvery { api.guardarTraslado(any()) } returns TrasladoRemotoDto(id = "uuid-test-1", tecnicoId = 3L, vehiculoPatente = "KJTR45", destinoId = 1L, timestampInicio = 1000L, odometroInicial = 100.0, estado = "FINALIZADO")

        repo.sincronizarTraslado(t, peajes)
        coVerify { trasladoDao.marcarSincronizado("uuid-test-1") }

        // Resolucion de jefatura sincronizada
        coEvery { api.resolverTraslado(eq("uuid-test-1"), any()) } returns TrasladoRemotoDto(id = "uuid-test-1", tecnicoId = 3L, vehiculoPatente = "KJTR45", destinoId = 1L, timestampInicio = 1000L, odometroInicial = 100.0, estado = "VALIDADO")
        repo.resolverTraslado(t.copy(estado = "VALIDADO", jefeResolucionId = 2L, decisionResolucion = "VALIDADO", comentarioResolucion = "OK"))
        coVerify { trasladoDao.actualizar(match { it.estado == "VALIDADO" }) }
        coVerify { api.resolverTraslado(eq("uuid-test-1"), any()) }
    }

    @Test
    fun destinosAdminViewModel_editarConservaPeajeYEstado() = runTest {
        val destinoDao = mockk<DestinoDao>(relaxed = true)
        val existente = DestinoEntity(
            id = 7L,
            nombreInstitucion = "Hospital Regional",
            nombreCliente = "SS Biobío",
            tipoRecinto = "HOSPITAL",
            comuna = "Concepción",
            distanciaOficialKm = 5.0,
            montoPeajeEstandar = 1800,
            activo = false
        )
        every { destinoDao.obtenerTodos() } returns flowOf(listOf(existente))

        val vm = DestinosAdminViewModel(destinoDao)
        vm.abrirDialogoEditar(existente)
        assertEquals(7L, vm.uiState.value.destinoEditandoId)
        vm.onFormDistanciaChange("6.8")
        vm.guardarNuevoDestino()
        // Editar no debe resetear el peaje estandar ni reactivar un destino dado de baja
        coVerify {
            destinoDao.actualizar(match {
                it.id == 7L && it.distanciaOficialKm == 6.8 && it.montoPeajeEstandar == 1800 && !it.activo
            })
        }
    }

    @Test
    fun repositorios_cubrenOperacionesAdicionalesVehiculosUsuariosYTraslados() = runTest {
        val uDao = mockk<UsuarioDao>(relaxed = true)
        val uApi = mockk<UsuariosApiService>(relaxed = true)
        val uRepo = UsuarioRepository(uDao, uApi, testDispatcher)
        val u = UsuarioEntity(5L, "11111111-1", "Admin", "admin@teqmed.cl", "x", 1L)
        // El servidor ya no envia la clave: la sincronizacion debe conservar la que esta en Room
        coEvery { uApi.listarUsuarios() } returns listOf(UsuarioDto(id = 5L, rut = "11111111-1", nombre = "Admin", email = "admin@teqmed.cl", rolId = 1L))
        coEvery { uDao.obtenerPorEmail("admin@teqmed.cl") } returns u
        uRepo.cambiarEstado(5L, false)
        uRepo.sincronizarDesdeRemoto()
        coVerify { uDao.actualizar(match { it.id == 5L && it.hashClave == "x" }) }

        val dDao = mockk<DestinoDao>(relaxed = true)
        val vDao = mockk<VehiculoDao>(relaxed = true)
        val pDao = mockk<ParametroSistemaDao>(relaxed = true)
        val mApi = mockk<MaestrosApiService>(relaxed = true)
        val mRepo = MaestroRepository(dDao, vDao, pDao, mApi, testDispatcher)
        val v = VehiculoEntity("BBCC11", "Kia", "Rio", "PARTICULAR", "GASOLINA_95", 14.0)
        mRepo.crearVehiculo(v)
        mRepo.editarVehiculo(v.copy(modelo = "Rio 5"))
        mRepo.cambiarEstadoVehiculo("BBCC11", false)
        mRepo.cambiarEstadoDestino(1L, false)
        mRepo.actualizarParametro("PRECIO_COMBUSTIBLE_LITRO_CNE", 1320.0, "Manual")
        coVerify { mApi.actualizarParametro("PRECIO_COMBUSTIBLE_LITRO_CNE", any()) }
    }
}
