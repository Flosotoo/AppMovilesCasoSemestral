package com.example.teqmed.data.repository

import com.example.teqmed.data.local.UsuarioDao
import com.example.teqmed.data.local.UsuarioEntity
import com.example.teqmed.data.remote.UsuariosApiService
import com.example.teqmed.data.remote.dto.EstadoRequestDto
import com.example.teqmed.data.remote.dto.toDto
import com.example.teqmed.data.remote.dto.toEntity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Repositorio Offline-First de usuarios conectado a ms-usuarios (:8081).
 * Usa upsert no destructivo para resguardar FKs RESTRICT en Room.
 */
class UsuarioRepository(
    private val usuarioDao: UsuarioDao,
    private val api: UsuariosApiService,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    suspend fun crearUsuario(usuario: UsuarioEntity): Long = withContext(ioDispatcher) {
        val remoto = runCatching { api.crearUsuario(usuario.toDto()) }.getOrNull()
        val entidadFinal = if (remoto?.id != null) usuario.copy(id = remoto.id) else usuario
        usuarioDao.insertar(entidadFinal)
    }

    suspend fun cambiarEstado(id: Long, activo: Boolean) = withContext(ioDispatcher) {
        usuarioDao.cambiarEstado(id, activo)
        runCatching { api.cambiarEstado(id, EstadoRequestDto(activo)) }
    }

    suspend fun eliminarUsuario(usuario: UsuarioEntity) = withContext(ioDispatcher) {
        usuarioDao.eliminar(usuario)
        runCatching { api.eliminarUsuario(usuario.id) }
    }

    suspend fun sincronizarDesdeRemoto() = withContext(ioDispatcher) {
        val remotos = runCatching { api.listarUsuarios() }.getOrNull() ?: return@withContext
        for (dto in remotos) {
            val entidad = dto.toEntity()
            val existente = usuarioDao.obtenerPorEmail(entidad.email)
                ?: usuarioDao.obtenerPorRut(entidad.rut)
                ?: if (entidad.id > 0L) usuarioDao.obtenerPorId(entidad.id) else null
            if (existente != null) {
                usuarioDao.actualizar(entidad.copy(id = existente.id))
            } else {
                runCatching { usuarioDao.insertar(entidad) }
            }
        }
    }
}
