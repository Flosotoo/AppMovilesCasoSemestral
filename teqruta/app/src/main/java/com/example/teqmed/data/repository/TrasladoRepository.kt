package com.example.teqmed.data.repository

import com.example.teqmed.data.local.PeajeDao
import com.example.teqmed.data.local.PeajeEntity
import com.example.teqmed.data.local.TrasladoDao
import com.example.teqmed.data.local.TrasladoEntity
import com.example.teqmed.data.remote.TrasladosApiService
import com.example.teqmed.data.remote.dto.toEntity
import com.example.teqmed.data.sync.ResultadoEnvio
import com.example.teqmed.data.sync.enviarTrasladoAlServidor
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/**
 * Repositorio Offline-First de traslados conectado a ms-traslados (:8083).
 */
class TrasladoRepository(
    private val trasladoDao: TrasladoDao,
    private val peajeDao: PeajeDao,
    private val api: TrasladosApiService,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    suspend fun sincronizarTraslado(traslado: TrasladoEntity, peajes: List<PeajeEntity>? = null): Boolean = withContext(ioDispatcher) {
        val listaPeajes = peajes ?: peajeDao.obtenerPorTraslado(traslado.id)
        val ok = enviarTrasladoAlServidor(api, trasladoDao, traslado, listaPeajes).terminado
        if (ok) {
            trasladoDao.marcarSincronizado(traslado.id)
        }
        ok
    }

    /**
     * Guarda la resolucion del jefe con la hora de su telefono. Queda PENDIENTE_OFFLINE hasta
     * que el servidor la confirme: si no hay red, el SincronizadorTraslados la reenvia (por el
     * mismo PATCH, con la hora original) cuando vuelve la conexion.
     */
    suspend fun resolverTraslado(traslado: TrasladoEntity): ResultadoEnvio = withContext(ioDispatcher) {
        val pendiente = traslado.copy(estadoSincronizacion = "PENDIENTE_OFFLINE")
        trasladoDao.actualizar(pendiente)
        val resultado = enviarTrasladoAlServidor(api, trasladoDao, pendiente, emptyList())
        if (resultado.terminado) {
            trasladoDao.marcarSincronizado(pendiente.id)
        }
        resultado
    }

    /**
     * Baja los traslados de ms-traslados a Room, para que el jefe y gerencia vean los
     * traslados registrados desde otros telefonos.
     * - Si el traslado tiene cambios locales aun no enviados (PENDIENTE_OFFLINE), se respeta
     *   la version local: esos cambios son mas nuevos y el sincronizador los subira.
     * - Si ya existe, se usa actualizar (no REPLACE) para no borrar sus peajes por el CASCADE.
     * - Si falta el tecnico, vehiculo o destino en Room (FK), ese traslado se omite.
     * Devuelve cuantos traslados se guardaron.
     */
    suspend fun sincronizarDesdeRemoto(): Int {
        // Al abrir la app la piden MainActivity y el sincronizador casi a la vez: si ya hay una
        // descarga en curso no se repite (cada una baja todos los traslados con sus fotos)
        if (!descargando.tryLock()) return 0
        return try {
            descargarTraslados()
        } finally {
            descargando.unlock()
        }
    }

    private val descargando = Mutex()

    private suspend fun descargarTraslados(): Int = withContext(ioDispatcher) {
        val remotos = runCatching { api.listarTraslados() }.getOrNull() ?: return@withContext 0
        var guardados = 0
        for (dto in remotos) {
            val local = trasladoDao.obtenerPorId(dto.id)
            if (local != null && local.estadoSincronizacion == "PENDIENTE_OFFLINE") continue

            val ok = runCatching {
                val entidad = dto.toEntity()
                if (local != null) trasladoDao.actualizar(entidad) else trasladoDao.insertar(entidad)
                peajeDao.eliminarPorTraslado(dto.id)
                if (dto.peajes.isNotEmpty()) {
                    peajeDao.insertarTodos(dto.peajes.map {
                        PeajeEntity(trasladoId = dto.id, monto = it.monto, fotoUri = it.fotoUri, timestampFoto = it.timestampFoto, fotoBase64 = it.fotoBase64)
                    })
                }
            }.isSuccess
            if (ok) guardados++
        }
        guardados
    }
}
