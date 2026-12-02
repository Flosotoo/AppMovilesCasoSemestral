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

/** Resultado de enviar un traslado al servidor. */
enum class ResultadoEnvio {
    /** El servidor lo recibio. */
    ENVIADO,
    /** Sin conexion o error del servidor: queda PENDIENTE_OFFLINE y se reintenta. */
    PENDIENTE,
    /** El servidor ya tenia otra version (409): se bajo la del servidor y no se reintenta. */
    CONFLICTO;

    /** true si ya no queda nada por reintentar (se puede marcar SINCRONIZADO). */
    val terminado: Boolean get() = this != PENDIENTE
}

/**
 * Envia un traslado guardado en el telefono a ms-traslados.
 *
 * - Traslado del tecnico (EN_CURSO / FINALIZADO): POST completo con peajes y horas locales.
 * - Correccion de un traslado OBSERVADO (FINALIZADO con la observacion del jefe guardada):
 *   PUT /correccion, que lo devuelve a FINALIZADO en el servidor.
 * - Resolucion del jefe: PATCH /resolucion con la hora en que resolvio en su telefono.
 *
 * Si el servidor responde 409 (otro jefe ya lo resolvio, o el traslado ya no esta observado),
 * manda el servidor: se baja su version y se deja de reintentar.
 */
internal suspend fun enviarTrasladoAlServidor(
    api: TrasladosApiService,
    trasladoDao: TrasladoDao,
    traslado: TrasladoEntity,
    peajes: List<PeajeEntity>
): ResultadoEnvio {
    val jefeId = traslado.jefeResolucionId
    return try {
        when {
            traslado.estado in ESTADOS_RESUELTOS && jefeId != null -> api.resolverTraslado(
                traslado.id,
                ResolucionRequestDto(
                    jefeResolucionId = jefeId,
                    decisionResolucion = traslado.decisionResolucion ?: traslado.estado,
                    comentarioResolucion = traslado.comentarioResolucion ?: "",
                    timestampResolucion = traslado.timestampResolucion
                )
            )
            esCorreccion(traslado) -> api.corregirTraslado(traslado.id, traslado.toRemoteDto(peajes))
            else -> {
                val remoto = api.guardarTraslado(traslado.toRemoteDto(peajes))
                if (remoto.estado in ESTADOS_RESUELTOS) {
                    trasladoDao.actualizar(remoto.toEntity())
                }
            }
        }
        ResultadoEnvio.ENVIADO
    } catch (e: HttpException) {
        if (e.code() == 409) {
            val bajado = runCatching { trasladoDao.actualizar(api.obtenerTraslado(traslado.id).toEntity()) }.isSuccess
            if (bajado) ResultadoEnvio.CONFLICTO else ResultadoEnvio.PENDIENTE
        } else {
            ResultadoEnvio.PENDIENTE
        }
    } catch (e: Exception) {
        ResultadoEnvio.PENDIENTE
    }
}

/** Un traslado FINALIZADO que conserva la observacion del jefe es una correccion del tecnico. */
internal fun esCorreccion(traslado: TrasladoEntity): Boolean =
    traslado.estado == "FINALIZADO" && traslado.decisionResolucion == "OBSERVADO"
