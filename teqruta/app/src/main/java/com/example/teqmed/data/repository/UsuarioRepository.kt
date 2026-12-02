package com.example.teqmed.data.repository

import com.example.teqmed.data.local.UsuarioDao
import com.example.teqmed.data.local.UsuarioEntity
import com.example.teqmed.data.remote.UsuariosApiService
import com.example.teqmed.data.remote.dto.EstadoRequestDto
import com.example.teqmed.data.remote.dto.LoginRequestDto
import com.example.teqmed.data.remote.dto.toDto
import com.example.teqmed.data.remote.dto.toEntity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/** Respuesta del login contra ms-usuarios. */
enum class ResultadoLoginRemoto { OK, CREDENCIALES_INVALIDAS, CUENTA_INACTIVA, SIN_CONEXION }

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

    /**
     * Valida las credenciales en ms-usuarios (POST /api/auth/login).
     * - 200: deja la cuenta al dia en Room (clave incluida) para que despues funcione sin red.
     * - 401 / 403: el servidor manda; no se intenta el login local.
     * - Sin red o servidor caido: SIN_CONEXION, y el ViewModel valida contra Room (modo offline).
     */
    suspend fun loginRemoto(email: String, clave: String): ResultadoLoginRemoto = withContext(ioDispatcher) {
        val respuesta = try {
            api.login(LoginRequestDto(email, clave))
        } catch (e: Exception) {
            return@withContext ResultadoLoginRemoto.SIN_CONEXION
        }

        when {
            respuesta.isSuccessful -> {
                val remoto = respuesta.body() ?: return@withContext ResultadoLoginRemoto.SIN_CONEXION
                val local = usuarioDao.obtenerPorEmail(remoto.email)
                if (local != null) {
                    usuarioDao.actualizar(local.copy(hashClave = clave, activo = true, rolId = remoto.rolId))
                } else {
                    // Cuenta creada desde otro equipo que aun no llegaba a este telefono
                    runCatching {
                        usuarioDao.insertar(
                            UsuarioEntity(
                                id = remoto.id,
                                rut = remoto.rut,
                                nombre = remoto.nombre,
                                email = remoto.email,
                                hashClave = clave,
                                rolId = remoto.rolId,
                                consentimientoUbicacion = remoto.consentimientoUbicacion
                            )
                        )
                    }
                }
                ResultadoLoginRemoto.OK
            }
            respuesta.code() == 401 -> ResultadoLoginRemoto.CREDENCIALES_INVALIDAS
            respuesta.code() == 403 -> {
                usuarioDao.obtenerPorEmail(email)?.let { usuarioDao.cambiarEstado(it.id, false) }
                ResultadoLoginRemoto.CUENTA_INACTIVA
            }
            else -> ResultadoLoginRemoto.SIN_CONEXION
        }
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
