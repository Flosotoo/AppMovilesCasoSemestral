package com.example.teqmed.data.repository

import com.example.teqmed.data.local.ParametroSistemaDao
import com.example.teqmed.data.local.ParametroSistemaEntity
import com.example.teqmed.data.remote.ClienteTarifaCne
import com.example.teqmed.domain.model.FuenteTarifa
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class TarifaCombustibleRepositoryTest {

    private class FakeDao(var entidadGuardada: ParametroSistemaEntity? = null) : ParametroSistemaDao {
        override suspend fun obtenerPorTipo(tipo: String): ParametroSistemaEntity? = entidadGuardada
        override fun obtenerPorTipoFlow(tipo: String): Flow<ParametroSistemaEntity?> = flowOf(entidadGuardada)
        override fun obtenerTodos(): Flow<List<ParametroSistemaEntity>> = flowOf(listOfNotNull(entidadGuardada))
        override suspend fun insertar(parametro: ParametroSistemaEntity): Long {
            entidadGuardada = parametro
            return 1L
        }
        override suspend fun actualizar(parametro: ParametroSistemaEntity) {
            entidadGuardada = parametro
        }
        override suspend fun actualizarValorPorTipo(tipo: String, valor: Double, fecha: Long) {
            entidadGuardada = entidadGuardada?.copy(valor = valor, fechaActualizacion = fecha)
        }
        override suspend fun contar(): Int = if (entidadGuardada != null) 1 else 0
        override suspend fun obtenerPendientesSync(): List<ParametroSistemaEntity> =
            listOfNotNull(entidadGuardada?.takeIf { it.pendienteSync })
        override suspend fun marcarSincronizado(tipo: String, fecha: Long) {
            entidadGuardada = entidadGuardada?.copy(pendienteSync = false)
        }
    }

    private class FakeCliente(
        var responderExito: Boolean = true,
        var precioAResponder: Double = 1350.0
    ) : ClienteTarifaCne {
        val tiposConsultados = mutableListOf<String>()
        override suspend fun consultarPrecioOnline(tipoParametro: String): Double {
            tiposConsultados += tipoParametro
            if (responderExito) return precioAResponder
            throw IOException("Sin conexion a red (Modo Avion)")
        }
    }

    @Test
    fun sinServidorYSinDatoLocal_devuelveNullEnVezDeUnPrecioInventado() = runBlocking {
        val repo = TarifaCombustibleRepository(FakeCliente(responderExito = false), FakeDao())

        assertNull(repo.obtenerPrecioLitroVigente("PRECIO_LITRO_DIESEL"))
    }

    @Test
    fun consultaElPrecioDelCombustiblePedido() = runBlocking {
        val cliente = FakeCliente(responderExito = true, precioAResponder = 1010.0)
        val dao = FakeDao()
        val repo = TarifaCombustibleRepository(cliente, dao)

        val resultado = repo.obtenerPrecioLitroVigente("PRECIO_LITRO_DIESEL")

        assertEquals(1010.0, resultado!!.precioLitro, 0.001)
        assertEquals(listOf("PRECIO_LITRO_DIESEL"), cliente.tiposConsultados)
        assertEquals("PRECIO_LITRO_DIESEL", dao.entidadGuardada!!.tipo)
    }

    @Test
    fun sincronizacionExplicita_actualizaLosCuatroPrecios() = runBlocking {
        val cliente = FakeCliente(responderExito = true, precioAResponder = 1300.0)
        val repo = TarifaCombustibleRepository(cliente, FakeDao())

        repo.sincronizarConCneOnline()

        assertEquals(TarifaCombustibleRepository.PARAMETROS_PRECIO, cliente.tiposConsultados)
    }

    @Test
    fun nivel1_conInternet_obtienePrecioOnlineYGuardaEnRoom() = runBlocking {
        val dao = FakeDao()
        val cliente = FakeCliente(responderExito = true, precioAResponder = 1350.0)
        val repo = TarifaCombustibleRepository(cliente, dao)

        val resultado = repo.obtenerPrecioLitroVigente()

        assertEquals(1350.0, resultado!!.precioLitro, 0.001)
        assertEquals(FuenteTarifa.ONLINE, resultado.fuente)
        assertNotNull(dao.entidadGuardada)
        assertEquals(1350.0, dao.entidadGuardada!!.valor, 0.001)
    }

    @Test
    fun nivel2_sinInternet_leeValorPreSembradoEnRoom() = runBlocking {
        // En Room está el valor sembrado en DatosIniciales ($1.240) o última actualización
        val dao = FakeDao(
            ParametroSistemaEntity(
                tipo = "PRECIO_COMBUSTIBLE_LITRO_CNE",
                valor = 1240.0,
                fuenteReferencia = "Comisión Nacional de Energía (CNE / Energía Abierta)"
            )
        )
        val cliente = FakeCliente(responderExito = false) // Simula desconexión de red
        val repo = TarifaCombustibleRepository(cliente, dao)

        val resultado = repo.obtenerPrecioLitroVigente()

        assertEquals(1240.0, resultado!!.precioLitro, 0.001)
        assertEquals(FuenteTarifa.ROOM_CACHE, resultado.fuente)
    }

    @Test
    fun ajusteDelAdministradorSinEnviar_prevaleceSobreConsultaOnlineYPermiteSincronizacionExplicita() = runBlocking {
        // Precio cambiado sin conexion: aun no llega al servidor, manda el telefono
        val dao = FakeDao(
            ParametroSistemaEntity(
                id = 1L,
                tipo = "PRECIO_COMBUSTIBLE_LITRO_CNE",
                valor = 1400.0,
                fuenteReferencia = "Ajuste Manual Administrador",
                pendienteSync = true
            )
        )
        val cliente = FakeCliente(responderExito = true, precioAResponder = 1280.0)
        val repo = TarifaCombustibleRepository(cliente, dao)

        val vigente = repo.obtenerPrecioLitroVigente()
        assertEquals(1400.0, vigente!!.precioLitro, 0.001)
        assertEquals(FuenteTarifa.ROOM_CACHE, vigente.fuente)

        val forzado = repo.sincronizarConCneOnline()
        assertEquals(1280.0, forzado.precioLitro, 0.001)
        assertEquals(FuenteTarifa.ONLINE, forzado.fuente)
    }

    @Test
    fun ajusteManualYaEnviado_noQuedaPegado_seConsultaElServidor() = runBlocking {
        // Antes la etiqueta "Manual" hacia que el telefono ignorara al servidor para siempre
        val dao = FakeDao(
            ParametroSistemaEntity(id = 1L, tipo = "PRECIO_COMBUSTIBLE_LITRO_CNE", valor = 1400.0, fuenteReferencia = "Ajuste Manual Administrador")
        )
        val repo = TarifaCombustibleRepository(FakeCliente(responderExito = true, precioAResponder = 1450.0), dao)

        val vigente = repo.obtenerPrecioLitroVigente()

        assertEquals(1450.0, vigente!!.precioLitro, 0.001)
        assertEquals(FuenteTarifa.ONLINE, vigente.fuente)
    }
}
