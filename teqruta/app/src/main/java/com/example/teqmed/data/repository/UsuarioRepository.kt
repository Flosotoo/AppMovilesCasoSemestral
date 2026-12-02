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
import java.io.IOException

/**
 * Repositorio Offline-First de usuarios conectado a ms-usuarios (:8081).
 * Usa upsert no destructivo para resguardar FKs RESTRICT en Room.
 */
class UsuarioRepository(
    private val usuarioDao: UsuarioDao,
    private val api: UsuariosApiService,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    /**
     * La cuenta se crea primero en el servidor para que el id sea el mismo en todos los equipos.
     * Sin conexion lanza IOException y no se guarda nada localmente.
     */
    suspend fun crearUsuario(usuario: UsuarioEntity): Long = withContext(ioDispatcher) {
        val remoto = api.crearUsuario(usuario.toDto())
        val id = remoto.id ?: throw IOException("El servidor no devolvió el id del usuario")
        usuarioDao.insertar(usuario.copy(id = id))
    }

    suspend fun cambiarEstado(id: Long, activo: Boolean) = withContext(ioDispatcher) {
        usuarioDao.cambiarEstado(id, activo)
        runCatching { api.cambiarEstado(id, EstadoRequestDto(activo)) }
    }

    suspend fun sincronizarDesdeRemoto() = withContext(ioDispatcher) {
        val remotos = runCatching { api.listarUsuarios() }.getOrNull() ?: return@withContext
        for (dto in remotos) {
            val entidad = dto.toEntity()
            val existente = usuarioDao.obtenerPorEmail(entidad.email)
                ?: usuarioDao.obtenerPorRut(entidad.rut)
                ?: if (entidad.id > 0L) usuarioDao.obtenerPorId(entidad.id) else null
            if (existente != null) {
                // El servidor no envia la clave: se conserva la que ya estaba en el telefono
                usuarioDao.actualizar(entidad.copy(id = existente.id, hashClave = existente.hashClave))
            } else {
                runCatching { usuarioDao.insertar(entidad) }
            }
        }
    }
}
