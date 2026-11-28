package com.example.teqmed.data.repository

import com.example.teqmed.data.local.DestinoDao
import com.example.teqmed.data.local.DestinoEntity
import com.example.teqmed.data.local.ParametroSistemaDao
import com.example.teqmed.data.local.ParametroSistemaEntity
import com.example.teqmed.data.local.VehiculoDao
import com.example.teqmed.data.local.VehiculoEntity
import com.example.teqmed.data.remote.MaestrosApiService
import com.example.teqmed.data.remote.dto.EstadoRequestDto
import com.example.teqmed.data.remote.dto.ParametroRequestDto
import com.example.teqmed.data.remote.dto.toDto
import com.example.teqmed.data.remote.dto.toEntity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Repositorio Offline-First para flota, destinos y tarifas conectado a ms-flota-destinos (:8082).
 * Protege FKs RESTRICT de Room aplicando upsert no destructivo.
 */
class MaestroRepository(
    private val destinoDao: DestinoDao,
    private val vehiculoDao: VehiculoDao,
    private val parametroDao: ParametroSistemaDao,
    private val api: MaestrosApiService,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    // --- Destinos ---
    suspend fun crearDestino(destino: DestinoEntity): Long = withContext(ioDispatcher) {
        val remoto = runCatching { api.crearDestino(destino.toDto()) }.getOrNull()
        val entidad = if (remoto?.id != null) destino.copy(id = remoto.id) else destino
        destinoDao.insertar(entidad)
    }

    suspend fun editarDestino(destino: DestinoEntity) = withContext(ioDispatcher) {
        destinoDao.actualizar(destino)
        runCatching { api.editarDestino(destino.id, destino.toDto()) }
    }

    suspend fun cambiarEstadoDestino(id: Long, activo: Boolean) = withContext(ioDispatcher) {
        destinoDao.cambiarEstado(id, activo)
        runCatching { api.cambiarEstadoDestino(id, EstadoRequestDto(activo)) }
    }

    suspend fun eliminarDestino(destino: DestinoEntity) = withContext(ioDispatcher) {
        destinoDao.eliminar(destino)
        runCatching { api.eliminarDestino(destino.id) }
    }

    // --- Vehiculos ---
    suspend fun crearVehiculo(vehiculo: VehiculoEntity) = withContext(ioDispatcher) {
        vehiculoDao.insertar(vehiculo)
        runCatching { api.crearVehiculo(vehiculo.toDto()) }
    }

    suspend fun editarVehiculo(vehiculo: VehiculoEntity) = withContext(ioDispatcher) {
        vehiculoDao.actualizar(vehiculo)
        runCatching { api.editarVehiculo(vehiculo.patente, vehiculo.toDto()) }
    }

    suspend fun cambiarEstadoVehiculo(patente: String, activo: Boolean) = withContext(ioDispatcher) {
        vehiculoDao.cambiarEstado(patente, activo)
        runCatching { api.cambiarEstadoVehiculo(patente, EstadoRequestDto(activo)) }
    }

    suspend fun eliminarVehiculo(vehiculo: VehiculoEntity) = withContext(ioDispatcher) {
        vehiculoDao.eliminar(vehiculo)
        runCatching { api.eliminarVehiculo(vehiculo.patente) }
    }

    // --- Parametros ---
    suspend fun actualizarParametro(tipo: String, valor: Double, fuente: String) = withContext(ioDispatcher) {
        val existente = parametroDao.obtenerPorTipo(tipo)
        val now = System.currentTimeMillis()
        if (existente != null) {
            parametroDao.actualizar(existente.copy(valor = valor, fuenteReferencia = fuente, fechaActualizacion = now))
        } else {
            parametroDao.insertar(ParametroSistemaEntity(tipo = tipo, valor = valor, fuenteReferencia = fuente, fechaActualizacion = now))
        }
        runCatching { api.actualizarParametro(tipo, ParametroRequestDto(valor, fuente)) }
    }

    suspend fun sincronizarDesdeRemoto() = withContext(ioDispatcher) {
        runCatching { api.listarDestinos() }.getOrNull()?.forEach { dto ->
            val entidad = dto.toEntity()
            val existente = if (entidad.id > 0L) destinoDao.obtenerPorId(entidad.id) else null
            if (existente != null) destinoDao.actualizar(entidad) else runCatching { destinoDao.insertar(entidad) }
        }
        runCatching { api.listarVehiculos() }.getOrNull()?.forEach { dto ->
            val entidad = dto.toEntity()
            val existente = vehiculoDao.obtenerPorPatente(entidad.patente)
            if (existente != null) vehiculoDao.actualizar(entidad) else runCatching { vehiculoDao.insertar(entidad) }
        }
        runCatching { api.listarParametros() }.getOrNull()?.forEach { dto ->
            val existente = parametroDao.obtenerPorTipo(dto.tipo)
            if (existente != null) {
                parametroDao.actualizar(existente.copy(valor = dto.valor, fuenteReferencia = dto.fuenteReferencia, fechaActualizacion = dto.fechaActualizacion))
            } else {
                runCatching { parametroDao.insertar(dto.toEntity()) }
            }
        }
    }
}
