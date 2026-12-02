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
import retrofit2.HttpException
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
     * Con conexion la cuenta queda con el id del servidor (el mismo en todos los equipos).
     * Sin conexion se guarda con un id temporal negativo y se envia al volver la red.
     * Si el servidor la rechaza (RUT o correo ya registrados) se lanza el error y no se guarda.
     */
    suspend fun crearUsuario(usuario: UsuarioEntity): Long = withContext(ioDispatcher) {
        val ahora = System.currentTimeMillis()
        val conHora = usuario.copy(actualizadoEn = ahora)
        val remoto = try {
            api.crearUsuario(conHora.toDto().copy(id = null))
        } catch (e: IOException) {
            null // sin conexion
        }
        if (remoto?.id != null) {
            usuarioDao.insertar(conHora.copy(id = remoto.id, pendienteSync = false))
        } else {
            usuarioDao.insertar(conHora.copy(id = -ahora, pendienteSync = true))
        }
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
        val actual = usuarioDao.obtenerPorId(id) ?: return@withContext false
        val pendiente = actual.copy(activo = activo, actualizadoEn = System.currentTimeMillis(), pendienteSync = true)
        usuarioDao.actualizar(pendiente)
        enviarUsuario(pendiente)
    }

    /**
     * Envia una cuenta pendiente. Devuelve true si el servidor la recibio.
     * - id negativo: se creo sin conexion; se crea en el servidor y se cambia al id real.
     * - id normal: solo se envia el estado activo/inactivo con la hora del telefono
     *   (no la cuenta completa, para no pisar datos que el usuario cambio en su equipo).
     */
    private suspend fun enviarUsuario(u: UsuarioEntity): Boolean = runCatching {
        if (u.id < 0) {
            val idServidor = try {
                api.crearUsuario(u.toDto().copy(id = null)).id
            } catch (e: HttpException) {
                // 409: ya existe (por ejemplo, el envio anterior llego pero se corto la respuesta)
                if (e.code() == 409) api.listarUsuarios().firstOrNull { it.email.equals(u.email, true) }?.id else throw e
            } ?: return false
            if (usuarioDao.obtenerPorId(idServidor) != null) {
                usuarioDao.eliminarPorId(u.id)
            } else {
                usuarioDao.cambiarIdTemporal(u.id, idServidor)
            }
        } else {
            api.cambiarEstado(u.id, EstadoRequestDto(u.activo, u.actualizadoEn))
            usuarioDao.marcarSincronizado(u.id, u.actualizadoEn)
        }
        true
    }.getOrDefault(false)

    /** Envia las cuentas guardadas sin conexion. Devuelve cuantas llegaron al servidor. */
    suspend fun enviarPendientes(): Int = withContext(ioDispatcher) {
        runCatching { usuarioDao.obtenerPendientesSync() }.getOrDefault(emptyList())
            .count { enviarUsuario(it) }
    }

    suspend fun sincronizarDesdeRemoto() = withContext(ioDispatcher) {
        val remotos = runCatching { api.listarUsuarios() }.getOrNull() ?: return@withContext
        for (dto in remotos) {
            val entidad = dto.toEntity()
            val existente = usuarioDao.obtenerPorEmail(entidad.email)
                ?: usuarioDao.obtenerPorRut(entidad.rut)
                ?: if (entidad.id > 0L) usuarioDao.obtenerPorId(entidad.id) else null
            if (existente != null) {
                // Con un cambio local aun no enviado se respeta la version del telefono
                if (existente.pendienteSync) continue
                // El servidor no envia la clave: se conserva la que ya estaba en el telefono
                usuarioDao.actualizar(entidad.copy(id = existente.id, hashClave = existente.hashClave))
            } else {
                runCatching { usuarioDao.insertar(entidad) }
            }
        }
    }
}
