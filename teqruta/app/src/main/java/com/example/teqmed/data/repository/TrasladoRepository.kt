package com.example.teqmed.data.repository

import com.example.teqmed.data.local.PeajeDao
import com.example.teqmed.data.local.PeajeEntity
import com.example.teqmed.data.local.TrasladoDao
import com.example.teqmed.data.local.TrasladoEntity
import com.example.teqmed.data.remote.TrasladosApiService
import com.example.teqmed.data.remote.dto.ResolucionRequestDto
import com.example.teqmed.data.remote.dto.toRemoteDto
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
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
        val ok = runCatching { api.guardarTraslado(traslado.toRemoteDto(listaPeajes)) }.isSuccess
        if (ok) {
            trasladoDao.marcarSincronizado(traslado.id)
        }
        ok
    }

    suspend fun resolverTraslado(traslado: TrasladoEntity) = withContext(ioDispatcher) {
        trasladoDao.actualizar(traslado)
        val jefeId = traslado.jefeResolucionId ?: return@withContext
        val decision = traslado.decisionResolucion ?: traslado.estado
        val comentario = traslado.comentarioResolucion ?: ""
        val ok = runCatching {
            api.resolverTraslado(traslado.id, ResolucionRequestDto(jefeId, decision, comentario))
        }.isSuccess
        if (ok) {
            trasladoDao.marcarSincronizado(traslado.id)
        }
    }

    suspend fun eliminarTraslado(traslado: TrasladoEntity) = withContext(ioDispatcher) {
        trasladoDao.eliminar(traslado)
        runCatching { api.eliminarTraslado(traslado.id) }
    }
}
