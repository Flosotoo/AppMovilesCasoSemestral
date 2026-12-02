package com.example.teqmed.data.sync

import com.example.teqmed.data.local.PeajeEntity
import com.example.teqmed.data.local.TrasladoDao
import com.example.teqmed.data.local.TrasladoEntity
import com.example.teqmed.data.remote.TrasladosApiService
import com.example.teqmed.data.remote.dto.ResolucionRequestDto
import com.example.teqmed.data.remote.dto.toEntity
import com.example.teqmed.data.remote.dto.toRemoteDto
import retrofit2.HttpException

private val ESTADOS_RESUELTOS = setOf("VALIDADO", "OBSERVADO", "RECHAZADO")

/**
 * Envia un traslado guardado en el telefono a ms-traslados. Devuelve true si ya no hay
 * nada pendiente (se puede marcar SINCRONIZADO).
 *
 * - Traslado del tecnico (EN_CURSO / FINALIZADO): POST completo con peajes y horas locales.
 * - Resolucion del jefe: PATCH /resolucion con la hora en que resolvio en su telefono.
 *   Si el servidor responde 409 (otro jefe ya lo resolvio, o el traslado cambio), manda el
 *   servidor: se baja su version y se deja de reintentar, para no pisar la otra resolucion.
 */
internal suspend fun enviarTrasladoAlServidor(
    api: TrasladosApiService,
    trasladoDao: TrasladoDao,
    traslado: TrasladoEntity,
    peajes: List<PeajeEntity>
): Boolean {
    val jefeId = traslado.jefeResolucionId
    if (traslado.estado !in ESTADOS_RESUELTOS || jefeId == null) {
        return runCatching {
            val remoto = api.guardarTraslado(traslado.toRemoteDto(peajes))
            if (remoto.estado in ESTADOS_RESUELTOS) {
                trasladoDao.actualizar(remoto.toEntity())
            }
        }.isSuccess
    }
    return try {
        api.resolverTraslado(
            traslado.id,
            ResolucionRequestDto(
                jefeResolucionId = jefeId,
                decisionResolucion = traslado.decisionResolucion ?: traslado.estado,
                comentarioResolucion = traslado.comentarioResolucion ?: "",
                timestampResolucion = traslado.timestampResolucion
            )
        )
        true
    } catch (e: HttpException) {
        if (e.code() == 409) {
            runCatching { trasladoDao.actualizar(api.obtenerTraslado(traslado.id).toEntity()) }.isSuccess
        } else {
            false
        }
    } catch (e: Exception) {
        false
    }
}
