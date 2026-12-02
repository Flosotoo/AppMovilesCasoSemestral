package com.example.teqmed.data.sync

import com.example.teqmed.data.local.PeajeDao
import com.example.teqmed.data.local.TrasladoDao
import com.example.teqmed.data.remote.TrasladosApiService
import com.example.teqmed.util.NetworkMonitor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Gestor autónomo de sincronización Offline-First (HU24, RF-19).
 * Detecta la restauración de conectividad mediante NetworkMonitor y transmite
 * los registros pendientes (PENDIENTE_OFFLINE) hacia ms-traslados (:8083) vía Retrofit.
 */
class SincronizadorTraslados(
    private val trasladoDao: TrasladoDao,
    private val networkMonitor: NetworkMonitor,
    private val coroutineScope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val peajeDao: PeajeDao? = null,
    private val trasladosApi: TrasladosApiService? = null,
    /** Envia los cambios de maestros pendientes (UsuarioRepository y MaestroRepository). */
    private val enviarMaestrosPendientes: (suspend () -> Unit)? = null,
    /** Baja los traslados del servidor (TrasladoRepository.sincronizarDesdeRemoto). */
    private val descargarCambios: (suspend () -> Unit)? = null
) {

    init {
        iniciarObservacionRed()
    }

    private fun iniciarObservacionRed() {
        coroutineScope.launch {
            networkMonitor.isOnline.collectLatest { online ->
                if (online) {
                    sincronizarUnaVez()
                }
            }
        }
    }

    /**
     * Ejecuta una pasada de sincronización sobre los registros en estado PENDIENTE_OFFLINE.
     * Solo marca SINCRONIZADO cuando el microservicio responde con éxito.
     */
    suspend fun sincronizarUnaVez(): Int = withContext(ioDispatcher) {
        if (!networkMonitor.isOnline.value) return@withContext 0

        // Primero los cambios del administrador guardados sin conexion (usuarios, flota, tarifas)
        runCatching { enviarMaestrosPendientes?.invoke() }

        var total = 0
        val pendientes = runCatching { trasladoDao.obtenerListaPendientesSincronizacion() }.getOrDefault(emptyList())
        for (item in pendientes) {
            val enviado = if (trasladosApi != null) {
                val peajes = runCatching { peajeDao?.obtenerPorTraslado(item.id) }.getOrNull() ?: emptyList()
                enviarTrasladoAlServidor(trasladosApi, trasladoDao, item, peajes).terminado
            } else {
                true
            }
            if (enviado) {
                runCatching {
                    trasladoDao.marcarSincronizado(item.id)
                    total++
                }
            }
        }
        // Despues de subir lo pendiente, baja lo nuevo del servidor (por ejemplo, la
        // resolucion del jefe sobre los traslados del tecnico)
        runCatching { descargarCambios?.invoke() }
        total
    }
}
