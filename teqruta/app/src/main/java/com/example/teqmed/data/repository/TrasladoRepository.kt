package com.example.teqmed.data.repository

import com.example.teqmed.data.local.PeajeDao
import com.example.teqmed.data.local.PeajeEntity
import com.example.teqmed.data.local.TrasladoDao
import com.example.teqmed.data.local.TrasladoEntity
import com.example.teqmed.data.remote.TrasladosApiService
import com.example.teqmed.data.remote.dto.ResolucionRequestDto
import com.example.teqmed.data.remote.dto.toEntity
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

    /**
     * Guarda la resolucion del jefe. Queda PENDIENTE_OFFLINE hasta que el servidor la confirme:
     * si no hay red, el SincronizadorTraslados la reenvia cuando vuelva la conexion.
     * (Antes el traslado seguia marcado SINCRONIZADO y la resolucion nunca llegaba al servidor.)
     */
    suspend fun resolverTraslado(traslado: TrasladoEntity) = withContext(ioDispatcher) {
        val pendiente = traslado.copy(estadoSincronizacion = "PENDIENTE_OFFLINE")
        trasladoDao.actualizar(pendiente)
        val jefeId = pendiente.jefeResolucionId ?: return@withContext
        val decision = pendiente.decisionResolucion ?: pendiente.estado
        val comentario = pendiente.comentarioResolucion ?: ""
        val ok = runCatching {
            api.resolverTraslado(pendiente.id, ResolucionRequestDto(jefeId, decision, comentario))
        }.isSuccess
        if (ok) {
            trasladoDao.marcarSincronizado(pendiente.id)
        }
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
    suspend fun sincronizarDesdeRemoto(): Int = withContext(ioDispatcher) {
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
                        PeajeEntity(trasladoId = dto.id, monto = it.monto, fotoUri = it.fotoUri, timestampFoto = it.timestampFoto)
                    })
                }
            }.isSuccess
            if (ok) guardados++
        }
        guardados
    }
}
