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
import com.example.teqmed.data.remote.dto.PeajeRemotoDto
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

        // Sin conexion se guarda igual en Room, con id temporal negativo y pendiente de envio
        coEvery { api.crearUsuario(any()) } throws IOException("ms-usuarios offline")
        repo.crearUsuario(nuevo.copy(rut = "87654321-4", email = "otro@teqmed.cl"))
        coVerify { dao.insertar(match { it.email == "otro@teqmed.cl" && it.id < 0 && it.pendienteSync }) }
    }

    @Test
    fun usuarioRepository_cuentaOfflineConRutOCorreoDeOtraPersona_quedaRechazadaSinMezclarse() = runTest {
        val dao = mockk<UsuarioDao>(relaxed = true)
        val api = mockk<UsuariosApiService>()
        val repo = UsuarioRepository(dao, api, testDispatcher)
        val temporal = UsuarioEntity(-600L, "12345678-5", "Luis Nuevo", "luis@teqmed.cl", "clave1", 3L, actualizadoEn = 600L, pendienteSync = true)
        coEvery { dao.obtenerPendientesSync() } returns listOf(temporal)
        coEvery { api.crearUsuario(any()) } throws retrofit2.HttpException(Response.error<Any>(409, "".toResponseBody(null)))
        // En el servidor el correo es de OTRA persona (otro RUT)
        coEvery { api.listarUsuarios() } returns listOf(UsuarioDto(id = 9L, rut = "99999999-9", nombre = "Luis Antiguo", email = "luis@teqmed.cl", rolId = 3L))

        repo.enviarPendientes()

        coVerify { dao.marcarRechazado(-600L, UsuarioRepository.MOTIVO_DUPLICADO) }
        coVerify(exactly = 0) { dao.cambiarIdTemporal(any(), any()) }
        coVerify(exactly = 0) { dao.eliminarPorId(any()) }

        // Misma cuenta (mismo RUT y correo): el envio anterior llego, se usa ese id
        coEvery { api.listarUsuarios() } returns listOf(UsuarioDto(id = 44L, rut = "12345678-5", nombre = "Luis Nuevo", email = "luis@teqmed.cl", rolId = 3L))
        coEvery { dao.obtenerPorId(44L) } returns null
        repo.enviarPendientes()
        coVerify { dao.cambiarIdTemporal(-600L, 44L) }

        // El administrador descarta la cuenta rechazada
        repo.descartarCuentaRechazada(-600L)
        coVerify { dao.eliminarPorId(-600L) }
    }

    @Test
    fun usuarioRepository_alVolverLaRedEnviaLaCuentaYCambiaElIdTemporal() = runTest {
        val dao = mockk<UsuarioDao>(relaxed = true)
        val api = mockk<UsuariosApiService>()
        val repo = UsuarioRepository(dao, api, testDispatcher)
        val temporal = UsuarioEntity(-500L, "87654321-4", "Otro", "otro@teqmed.cl", "clave1", 3L, actualizadoEn = 500L, pendienteSync = true)
        val desactivado = UsuarioEntity(7L, "77777777-7", "Pedro", "pedro@teqmed.cl", "x", 3L, activo = false, actualizadoEn = 900L, pendienteSync = true)
        coEvery { dao.obtenerPendientesSync() } returns listOf(temporal, desactivado)
        coEvery { dao.obtenerPorId(43L) } returns null
        coEvery { api.crearUsuario(any()) } returns UsuarioDto(id = 43L, rut = temporal.rut, nombre = temporal.nombre, email = temporal.email, rolId = 3L)
        coEvery { api.cambiarEstado(7L, any()) } returns UsuarioDto(id = 7L, rut = desactivado.rut, nombre = "Pedro", email = desactivado.email, rolId = 3L, activo = false)

        assertEquals(2, repo.enviarPendientes())

        coVerify { dao.cambiarIdTemporal(-500L, 43L) }
        // El estado viaja con la hora en que se cambio en el telefono
        coVerify { api.cambiarEstado(7L, match { !it.activo && it.actualizadoEn == 900L }) }
        coVerify { dao.marcarSincronizado(7L, 900L) }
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
        coVerify { destinoDao.actualizar(match { it.id == 15L && it.distanciaOficialKm == 9.0 && it.pendienteSync }) }
        // Con red se envia sin hora (0): el servidor usa la suya, asi un reloj desfasado no lo descarta
        coVerify { api.editarDestino(15L, match { it.actualizadoEn == 0L }) }
        coVerify { destinoDao.marcarSincronizado(15L, any()) }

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
    fun maestroRepository_sinConexionGuardaPendienteYLaDescargaNoLoPisa() = runTest {
        val destinoDao = mockk<DestinoDao>(relaxed = true)
        val vehiculoDao = mockk<VehiculoDao>(relaxed = true)
        val parametroDao = mockk<ParametroSistemaDao>(relaxed = true)
        val api = mockk<MaestrosApiService>()
        val repo = MaestroRepository(destinoDao, vehiculoDao, parametroDao, api, testDispatcher)

        // Sin red: el destino nuevo queda en Room con id temporal y el vehiculo editado queda pendiente
        coEvery { api.crearDestino(any()) } throws IOException("offline")
        coEvery { api.editarVehiculo(any(), any()) } throws IOException("offline")
        repo.crearDestino(DestinoEntity(nombreInstitucion = "Clinica Sur", nombreCliente = "Banmedica", tipoRecinto = "CLINICA", comuna = "Coronel", distanciaOficialKm = 20.0))
        coVerify { destinoDao.insertar(match { it.id < 0 && it.pendienteSync }) }
        val hilux = VehiculoEntity("KJTR45", "Toyota", "Hilux", "EMPRESA", "DIESEL", 13.0)
        repo.editarVehiculo(hilux)
        coVerify(exactly = 0) { vehiculoDao.marcarSincronizado(any(), any()) }

        // La descarga del servidor no pisa el cambio local pendiente
        coEvery { api.listarDestinos() } returns emptyList()
        coEvery { api.listarParametros() } returns emptyList()
        coEvery { api.listarVehiculos() } returns listOf(
            VehiculoDto(patente = "KJTR45", marca = "Toyota", modelo = "Hilux", propiedad = "EMPRESA", tipoCombustible = "DIESEL", rendimientoKmL = 12.0)
        )
        coEvery { vehiculoDao.obtenerPorPatente("KJTR45") } returns hilux.copy(pendienteSync = true)
        repo.sincronizarDesdeRemoto()
        coVerify(exactly = 0) { vehiculoDao.actualizar(match { it.rendimientoKmL == 12.0 }) }

        // Vuelve la red: se envia con su hora local; si el servidor no lo tenia (404) se crea
        val pendiente = hilux.copy(actualizadoEn = 700L, pendienteSync = true)
        coEvery { vehiculoDao.obtenerPendientesSync() } returns listOf(pendiente)
        coEvery { destinoDao.obtenerPendientesSync() } returns emptyList()
        coEvery { parametroDao.obtenerPendientesSync() } returns emptyList()
        coEvery { api.editarVehiculo("KJTR45", any()) } throws retrofit2.HttpException(Response.error<Any>(404, "".toResponseBody(null)))
        coEvery { api.crearVehiculo(any()) } returns VehiculoDto("KJTR45", "Toyota", "Hilux", "EMPRESA", "DIESEL", 13.0, actualizadoEn = 700L)
        assertEquals(1, repo.enviarPendientes())
        coVerify { api.crearVehiculo(match { it.actualizadoEn == 700L }) }
        coVerify { vehiculoDao.marcarSincronizado("KJTR45", 700L) }
    }

    @Test
    fun maestroRepository_siServidorRechazaCambioViejo_actualizaRoomConLaVersionGanadora() = runTest {
        val destinoDao = mockk<DestinoDao>(relaxed = true)
        val vehiculoDao = mockk<VehiculoDao>(relaxed = true)
        val parametroDao = mockk<ParametroSistemaDao>(relaxed = true)
        val api = mockk<MaestrosApiService>()
        val repo = MaestroRepository(destinoDao, vehiculoDao, parametroDao, api, testDispatcher)

        val vehLocalViejo = VehiculoEntity("KJTR45", "Toyota", "Hilux", "EMPRESA", "DIESEL", 11.0, actualizadoEn = 500L, pendienteSync = true)
        val vehServidorNuevo = VehiculoDto("KJTR45", "Toyota", "Hilux", "EMPRESA", "DIESEL", 14.5, activo = true, actualizadoEn = 900L)
        coEvery { destinoDao.obtenerPendientesSync() } returns emptyList()
        coEvery { parametroDao.obtenerPendientesSync() } returns emptyList()
        coEvery { vehiculoDao.obtenerPendientesSync() } returns listOf(vehLocalViejo)
        coEvery { api.editarVehiculo("KJTR45", any()) } returns vehServidorNuevo

        assertEquals(1, repo.enviarPendientes())
        coVerify {
            vehiculoDao.actualizar(match {
                it.patente == "KJTR45" && it.rendimientoKmL == 14.5 && it.actualizadoEn == 900L && !it.pendienteSync
            })
        }
    }

    @Test
    fun trasladoRepository_resolucionConConflicto_tomaLaVersionDelServidor() = runTest {
        val trasladoDao = mockk<TrasladoDao>(relaxed = true)
        val api = mockk<TrasladosApiService>()
        val repo = TrasladoRepository(trasladoDao, mockk(relaxed = true), api, testDispatcher)
        val servidor = TrasladoRemotoDto(id = "t-9", tecnicoId = 3L, vehiculoPatente = "KJTR45", destinoId = 1L, timestampInicio = 1000L,
            odometroInicial = 100.0, estado = "VALIDADO", jefeResolucionId = 8L)
        // Otro jefe ya lo valido: el servidor responde 409
        coEvery { api.resolverTraslado("t-9", any()) } throws retrofit2.HttpException(Response.error<Any>(409, "".toResponseBody(null)))
        coEvery { api.obtenerTraslado("t-9") } returns servidor

        repo.resolverTraslado(
            TrasladoEntity("t-9", 3L, "KJTR45", 1L, "IDA", 1000L, odometroInicial = 100.0, estado = "RECHAZADO",
                jefeResolucionId = 2L, decisionResolucion = "RECHAZADO", comentarioResolucion = "No", timestampResolucion = 5000L)
        )

        // Se usa el PATCH con la hora del telefono (nunca un POST que pise la otra resolucion)
        coVerify { api.resolverTraslado("t-9", match { it.timestampResolucion == 5000L }) }
        coVerify(exactly = 0) { api.guardarTraslado(any()) }
        coVerify { trasladoDao.actualizar(match { it.id == "t-9" && it.estado == "VALIDADO" && it.estadoSincronizacion == "SINCRONIZADO" }) }
        coVerify { trasladoDao.marcarSincronizado("t-9") }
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
        coVerify { trasladoDao.actualizar(match { it.estado == "VALIDADO" && it.estadoSincronizacion == "PENDIENTE_OFFLINE" }) }
        coVerify { api.resolverTraslado(eq("uuid-test-1"), any()) }
        coVerify(exactly = 2) { trasladoDao.marcarSincronizado("uuid-test-1") }

        // Sin red: la resolucion queda PENDIENTE_OFFLINE y NO se marca sincronizada (el sincronizador la reintenta)
        coEvery { api.resolverTraslado(any(), any()) } throws IOException("offline")
        repo.resolverTraslado(t.copy(estado = "RECHAZADO", jefeResolucionId = 2L, decisionResolucion = "RECHAZADO", comentarioResolucion = "No"))
        coVerify { trasladoDao.actualizar(match { it.estado == "RECHAZADO" && it.estadoSincronizacion == "PENDIENTE_OFFLINE" }) }
        coVerify(exactly = 2) { trasladoDao.marcarSincronizado("uuid-test-1") }
    }

    @Test
    fun trasladoRepository_bajaTrasladosDelServidorSinPisarCambiosLocalesPendientes() = runTest {
        val trasladoDao = mockk<TrasladoDao>(relaxed = true)
        val peajeDao = mockk<PeajeDao>(relaxed = true)
        val api = mockk<TrasladosApiService>()
        val repo = TrasladoRepository(trasladoDao, peajeDao, api, testDispatcher)

        coEvery { api.listarTraslados() } returns listOf(
            // Nuevo, registrado desde otro telefono
            TrasladoRemotoDto(id = "remoto-1", tecnicoId = 3L, vehiculoPatente = "KJTR45", destinoId = 1L, timestampInicio = 1000L,
                odometroInicial = 100.0, estado = "FINALIZADO", peajes = listOf(PeajeRemotoDto(monto = 1500))),
            // Existe en el telefono con una resolucion aun no enviada
            TrasladoRemotoDto(id = "local-pendiente", tecnicoId = 3L, vehiculoPatente = "KJTR45", destinoId = 1L, timestampInicio = 2000L,
                odometroInicial = 200.0, estado = "FINALIZADO")
        )
        coEvery { trasladoDao.obtenerPorId("remoto-1") } returns null
        coEvery { trasladoDao.obtenerPorId("local-pendiente") } returns TrasladoEntity(
            "local-pendiente", 3L, "KJTR45", 1L, "IDA", 2000L, odometroInicial = 200.0,
            estado = "VALIDADO", estadoSincronizacion = "PENDIENTE_OFFLINE"
        )

        val guardados = repo.sincronizarDesdeRemoto()

        assertEquals(1, guardados)
        coVerify { trasladoDao.insertar(match { it.id == "remoto-1" && it.estadoSincronizacion == "SINCRONIZADO" }) }
        coVerify { peajeDao.insertarTodos(match { it.size == 1 && it.first().monto == 1500 }) }
        coVerify(exactly = 0) { trasladoDao.actualizar(match { it.id == "local-pendiente" }) }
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
        coEvery { uDao.obtenerPorId(5L) } returns u
        uRepo.cambiarEstado(5L, false)
        coVerify { uDao.actualizar(match { it.id == 5L && !it.activo && it.pendienteSync }) }
        uRepo.sincronizarDesdeRemoto()
        coVerify { uDao.actualizar(match { it.id == 5L && it.hashClave == "x" }) }

        val dDao = mockk<DestinoDao>(relaxed = true)
        val vDao = mockk<VehiculoDao>(relaxed = true)
        val pDao = mockk<ParametroSistemaDao>(relaxed = true)
        val mApi = mockk<MaestrosApiService>(relaxed = true)
        val mRepo = MaestroRepository(dDao, vDao, pDao, mApi, testDispatcher)
        coEvery { pDao.obtenerPorTipo(any()) } returns null
        val v = VehiculoEntity("BBCC11", "Kia", "Rio", "PARTICULAR", "GASOLINA_95", 14.0)
        mRepo.crearVehiculo(v)
        mRepo.editarVehiculo(v.copy(modelo = "Rio 5"))
        mRepo.cambiarEstadoVehiculo("BBCC11", false)
        mRepo.cambiarEstadoDestino(1L, false)
        mRepo.actualizarParametro("PRECIO_COMBUSTIBLE_LITRO_CNE", 1320.0, "Manual")
        coVerify { mApi.actualizarParametro("PRECIO_COMBUSTIBLE_LITRO_CNE", any()) }
    }
}
