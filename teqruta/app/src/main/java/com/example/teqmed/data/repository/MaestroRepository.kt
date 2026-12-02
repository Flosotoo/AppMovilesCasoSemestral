package com.example.teqmed.data.repository

import com.example.teqmed.data.local.DestinoDao
import com.example.teqmed.data.local.DestinoEntity
import com.example.teqmed.data.local.ParametroSistemaDao
import com.example.teqmed.data.local.ParametroSistemaEntity
import com.example.teqmed.data.local.VehiculoDao
import com.example.teqmed.data.local.VehiculoEntity
import com.example.teqmed.data.remote.MaestrosApiService
import com.example.teqmed.data.remote.dto.ParametroRequestDto
import com.example.teqmed.data.remote.dto.toDto
import com.example.teqmed.data.remote.dto.toEntity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException

/**
 * Repositorio Offline-First para flota, destinos y tarifas conectado a ms-flota-destinos (:8082).
 *
 * Todo cambio se guarda primero en Room con la hora del telefono y pendienteSync = true.
 * Luego se intenta enviar; si no hay conexion queda pendiente y [enviarPendientes] lo manda
 * cuando vuelve la red (lo llama el SincronizadorTraslados).
 *
 * Hora del cambio: el envio inmediato (con red) manda 0 y el servidor usa su propia hora, asi
 * un reloj desfasado en el telefono no hace que se descarte. Solo lo que se guardo sin conexion
 * viaja con la hora del telefono, para no pisar un cambio mas nuevo hecho mientras tanto.
 */
class MaestroRepository(
    private val destinoDao: DestinoDao,
    private val vehiculoDao: VehiculoDao,
    private val parametroDao: ParametroSistemaDao,
    private val api: MaestrosApiService,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    // --- Destinos ---
    /**
     * Con conexion el destino queda con el id del servidor (el mismo en todos los equipos).
     * Sin conexion se guarda con un id temporal negativo que se cambia al enviarlo.
     */
    suspend fun crearDestino(destino: DestinoEntity): Long = withContext(ioDispatcher) {
        val ahora = System.currentTimeMillis()
        val conHora = destino.copy(actualizadoEn = ahora)
        val remoto = try {
            api.crearDestino(conHora.toDto().copy(id = null, actualizadoEn = SIN_HORA))
        } catch (_: IOException) {
            null
        }
        if (remoto?.id != null) {
            destinoDao.insertar(conHora.copy(id = remoto.id, pendienteSync = false))
        } else {
            destinoDao.insertar(conHora.copy(id = -ahora, pendienteSync = true))
        }
    }

    suspend fun editarDestino(destino: DestinoEntity) = withContext(ioDispatcher) {
        val pendiente = destino.copy(actualizadoEn = System.currentTimeMillis(), pendienteSync = true)
        destinoDao.actualizar(pendiente)
        enviarDestino(pendiente, horaTelefono = false)
    }

    suspend fun cambiarEstadoDestino(id: Long, activo: Boolean) = withContext(ioDispatcher) {
        val actual = destinoDao.obtenerPorId(id) ?: return@withContext false
        editarDestino(actual.copy(activo = activo))
    }

    /** Envia un destino pendiente. Devuelve true si el servidor lo recibio. */
    private suspend fun enviarDestino(d: DestinoEntity, horaTelefono: Boolean): Boolean = runCatching {
        val dto = d.toDto().copy(actualizadoEn = if (horaTelefono) d.actualizadoEn else SIN_HORA)
        if (d.id < 0) {
            // Creado sin conexion: se crea en el servidor y se reemplaza el id temporal
            val remoto = api.crearDestino(dto.copy(id = null))
            val idServidor = remoto.id ?: return false
            if (destinoDao.obtenerPorId(idServidor) != null) {
                destinoDao.reasignarTrasladosADestino(d.id, idServidor)
                destinoDao.eliminarPorId(d.id) // ya llego por la descarga: se quita la copia temporal
            } else {
                try {
                    destinoDao.cambiarIdTemporal(d.id, idServidor)
                } catch (_: Exception) {
                    // Si hay traslados referenciando el id temporal (FK sin CASCADE), insertamos y reasignamos
                    destinoDao.insertar(d.copy(id = idServidor, pendienteSync = false))
                    destinoDao.reasignarTrasladosADestino(d.id, idServidor)
                    destinoDao.eliminarPorId(d.id)
                }
            }
        } else {
            val remoto = api.editarDestino(d.id, dto)
            if (horaTelefono && remoto.actualizadoEn > d.actualizadoEn && remoto.nombreInstitucion.isNotBlank()) {
                destinoDao.actualizar(remoto.toEntity().copy(id = d.id, pendienteSync = false))
            } else {
                destinoDao.marcarSincronizado(d.id, d.actualizadoEn)
            }
        }
        true
    }.getOrDefault(false)

    // --- Vehiculos ---
    suspend fun crearVehiculo(vehiculo: VehiculoEntity) = withContext(ioDispatcher) {
        val pendiente = vehiculo.copy(actualizadoEn = System.currentTimeMillis(), pendienteSync = true)
        vehiculoDao.insertar(pendiente)
        enviarVehiculo(pendiente, horaTelefono = false)
    }

    suspend fun editarVehiculo(vehiculo: VehiculoEntity) = withContext(ioDispatcher) {
        val pendiente = vehiculo.copy(actualizadoEn = System.currentTimeMillis(), pendienteSync = true)
        vehiculoDao.actualizar(pendiente)
        enviarVehiculo(pendiente, horaTelefono = false)
    }

    suspend fun cambiarEstadoVehiculo(patente: String, activo: Boolean) = withContext(ioDispatcher) {
        val actual = vehiculoDao.obtenerPorPatente(patente) ?: return@withContext false
        editarVehiculo(actual.copy(activo = activo))
    }

    /** La patente es la llave: se intenta editar y, si el servidor aun no lo tiene (404), se crea. */
    private suspend fun enviarVehiculo(v: VehiculoEntity, horaTelefono: Boolean): Boolean = runCatching {
        val dto = v.toDto().copy(actualizadoEn = if (horaTelefono) v.actualizadoEn else SIN_HORA)
        val remoto = try {
            api.editarVehiculo(v.patente, dto)
        } catch (e: HttpException) {
            if (e.code() == 404) api.crearVehiculo(dto) else throw e
        }
        if (horaTelefono && remoto.actualizadoEn > v.actualizadoEn && remoto.marca.isNotBlank()) {
            vehiculoDao.actualizar(remoto.toEntity().copy(patente = v.patente, pendienteSync = false))
        } else {
            vehiculoDao.marcarSincronizado(v.patente, v.actualizadoEn)
        }
        true
    }.getOrDefault(false)

    // --- Parametros ---
    suspend fun actualizarParametro(tipo: String, valor: Double, fuente: String) = withContext(ioDispatcher) {
        val existente = parametroDao.obtenerPorTipo(tipo)
        val ahora = System.currentTimeMillis()
        val pendiente = existente?.copy(valor = valor, fuenteReferencia = fuente, fechaActualizacion = ahora, pendienteSync = true)
            ?: ParametroSistemaEntity(tipo = tipo, valor = valor, fuenteReferencia = fuente, fechaActualizacion = ahora, pendienteSync = true)
        if (existente != null) parametroDao.actualizar(pendiente) else parametroDao.insertar(pendiente)
        enviarParametro(pendiente, horaTelefono = false)
    }

    private suspend fun enviarParametro(p: ParametroSistemaEntity, horaTelefono: Boolean): Boolean = runCatching {
        val hora = if (horaTelefono) p.fechaActualizacion else SIN_HORA
        val remoto = api.actualizarParametro(p.tipo, ParametroRequestDto(p.valor, p.fuenteReferencia, hora))
        if (horaTelefono && remoto.fechaActualizacion > p.fechaActualizacion && remoto.valor > 0.0) {
            parametroDao.actualizar(
                p.copy(
                    valor = remoto.valor,
                    fuenteReferencia = remoto.fuenteReferencia,
                    fechaActualizacion = remoto.fechaActualizacion,
                    pendienteSync = false
                )
            )
        } else {
            parametroDao.marcarSincronizado(p.tipo, p.fechaActualizacion)
        }
        true
    }.getOrDefault(false)

    /** Envia los cambios guardados sin conexion. Devuelve cuantos llegaron al servidor. */
    suspend fun enviarPendientes(): Int = withContext(ioDispatcher) {
        var enviados = 0
        runCatching { destinoDao.obtenerPendientesSync() }.getOrDefault(emptyList())
            .forEach { if (enviarDestino(it, horaTelefono = true)) enviados++ }
        runCatching { vehiculoDao.obtenerPendientesSync() }.getOrDefault(emptyList())
            .forEach { if (enviarVehiculo(it, horaTelefono = true)) enviados++ }
        runCatching { parametroDao.obtenerPendientesSync() }.getOrDefault(emptyList())
            .forEach { if (enviarParametro(it, horaTelefono = true)) enviados++ }
        enviados
    }

    /**
     * Baja los maestros del servidor. Los registros con cambios locales aun no enviados
     * (pendienteSync) se respetan: son mas nuevos y se suben con [enviarPendientes].
     */
    suspend fun sincronizarDesdeRemoto() = withContext(ioDispatcher) {
        runCatching { api.listarDestinos() }.getOrNull()?.forEach { dto ->
            val entidad = dto.toEntity()
            val existente = if (entidad.id > 0L) destinoDao.obtenerPorId(entidad.id) else null
            when {
                existente == null -> runCatching { destinoDao.insertar(entidad) }
                !existente.pendienteSync -> destinoDao.actualizar(entidad)
            }
        }
        runCatching { api.listarVehiculos() }.getOrNull()?.forEach { dto ->
            val entidad = dto.toEntity()
            val existente = vehiculoDao.obtenerPorPatente(entidad.patente)
            when {
                existente == null -> runCatching { vehiculoDao.insertar(entidad) }
                !existente.pendienteSync -> vehiculoDao.actualizar(entidad)
            }
        }
        runCatching { api.listarParametros() }.getOrNull()?.forEach { dto ->
            val existente = parametroDao.obtenerPorTipo(dto.tipo)
            when {
                existente == null -> runCatching { parametroDao.insertar(dto.toEntity()) }
                !existente.pendienteSync -> parametroDao.actualizar(
                    existente.copy(valor = dto.valor, fuenteReferencia = dto.fuenteReferencia, fechaActualizacion = dto.fechaActualizacion)
                )
            }
        }
    }

    companion object {
        /** 0 = "usa la hora del servidor" (cambio hecho con red). */
        const val SIN_HORA = 0L
    }
}
