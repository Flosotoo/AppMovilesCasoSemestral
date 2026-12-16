package com.example.teqmed.data.repository

import com.example.teqmed.data.local.UsuarioDao
import com.example.teqmed.data.local.UsuarioEntity
import com.example.teqmed.data.remote.UsuariosApiService
import com.example.teqmed.data.remote.dto.EstadoRequestDto
import com.example.teqmed.data.remote.dto.LoginRequestDto
import com.example.teqmed.data.remote.dto.PerfilRequestDto
import com.example.teqmed.data.remote.dto.RecuperarClaveRequestDto
import com.example.teqmed.data.remote.dto.RegistroRequestDto
import retrofit2.Response
import com.example.teqmed.data.remote.dto.toDto
import com.example.teqmed.data.remote.dto.toEntity
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException

/** Resultado de registro, recuperacion de clave y modificacion de perfil contra ms-usuarios. */
enum class ResultadoCuenta { OK, DUPLICADO, DATOS_NO_COINCIDEN, CLAVE_INCORRECTA, DATOS_INVALIDOS, SIN_CONEXION }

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
            // Con red se manda sin hora (0): el servidor usa la suya
            api.crearUsuario(conHora.toDto().copy(id = null, actualizadoEn = SIN_HORA))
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

    /**
     * Registro desde el login (POST /api/auth/registro). Necesita conexion: el servidor es el que
     * asegura que el RUT y el correo no esten repetidos. La cuenta queda INACTIVA hasta que un
     * administrador la active, asi nadie entra como tecnico sin autorizacion.
     */
    suspend fun registrar(rut: String, nombre: String, email: String, clave: String): ResultadoCuenta =
        withContext(ioDispatcher) {
            val respuesta = llamar { api.registrar(RegistroRequestDto(rut, nombre, email, clave)) }
                ?: return@withContext ResultadoCuenta.SIN_CONEXION
            val remoto = respuesta.body()
            if (respuesta.isSuccessful && remoto?.id != null) {
                // Se guarda tambien en el telefono (inactiva) para que el admin la vea al tiro
                runCatching { usuarioDao.insertar(remoto.toEntity().copy(hashClave = clave, activo = false)) }
            }
            traducir(respuesta)
        }

    /**
     * Recuperacion de clave (POST /api/auth/recuperar): el usuario se identifica con su RUT y su
     * correo y elige una clave nueva. Si la cuenta ya estaba en el telefono, tambien se actualiza
     * aqui para que el login sin conexion use la clave nueva.
     */
    suspend fun recuperarClave(rut: String, email: String, claveNueva: String): ResultadoCuenta =
        withContext(ioDispatcher) {
            val respuesta = llamar { api.recuperarClave(RecuperarClaveRequestDto(rut, email, claveNueva)) }
                ?: return@withContext ResultadoCuenta.SIN_CONEXION
            if (respuesta.isSuccessful) {
                usuarioDao.obtenerPorEmail(email)?.let { usuarioDao.actualizar(it.copy(hashClave = claveNueva)) }
            }
            traducir(respuesta)
        }

    /**
     * Modificacion de perfil (PUT /api/usuarios/{id}/perfil). Pide la clave actual.
     * claveNueva vacia = la clave no cambia.
     */
    suspend fun actualizarPerfil(
        id: Long, nombre: String, email: String, claveActual: String, claveNueva: String
    ): ResultadoCuenta = withContext(ioDispatcher) {
        val respuesta = llamar { api.actualizarPerfil(id, PerfilRequestDto(nombre, email, claveActual, claveNueva)) }
            ?: return@withContext ResultadoCuenta.SIN_CONEXION
        if (respuesta.isSuccessful) {
            usuarioDao.obtenerPorId(id)?.let { local ->
                usuarioDao.actualizar(
                    local.copy(
                        nombre = nombre,
                        email = email,
                        hashClave = claveNueva.ifBlank { local.hashClave }
                    )
                )
            }
        }
        traducir(respuesta)
    }

    /** Ejecuta la llamada; null si no hay conexion o el servidor no responde. */
    private suspend fun <T> llamar(llamada: suspend () -> Response<T>): Response<T>? =
        try { llamada() } catch (e: IOException) { null }

    private fun traducir(respuesta: Response<*>): ResultadoCuenta = when {
        respuesta.isSuccessful -> ResultadoCuenta.OK
        respuesta.code() == 409 -> ResultadoCuenta.DUPLICADO
        respuesta.code() == 404 -> ResultadoCuenta.DATOS_NO_COINCIDEN
        respuesta.code() == 401 -> ResultadoCuenta.CLAVE_INCORRECTA
        respuesta.code() == 400 -> ResultadoCuenta.DATOS_INVALIDOS
        else -> ResultadoCuenta.SIN_CONEXION
    }

    suspend fun cambiarEstado(id: Long, activo: Boolean) = withContext(ioDispatcher) {
        val actual = usuarioDao.obtenerPorId(id) ?: return@withContext false
        val pendiente = actual.copy(activo = activo, actualizadoEn = System.currentTimeMillis(), pendienteSync = true)
        usuarioDao.actualizar(pendiente)
        enviarUsuario(pendiente, horaTelefono = false)
    }

    /** Quita del telefono una cuenta creada sin conexion que el servidor rechazo. */
    suspend fun descartarCuentaRechazada(id: Long) = withContext(ioDispatcher) {
        if (id < 0) usuarioDao.eliminarPorId(id)
    }

    /**
     * Envia una cuenta pendiente. Devuelve true si ya no queda nada por reintentar.
     * - id negativo: se creo sin conexion; se crea en el servidor y se cambia al id real.
     *   Si el servidor responde 409:
     *     * misma cuenta (mismo RUT y correo): el envio anterior llego pero se corto la respuesta,
     *       se usa ese id;
     *     * otra persona con ese RUT o correo: se marca rechazada con el motivo para que el
     *       administrador la vea y la descarte (no se mezcla con la cuenta existente).
     * - id normal: solo se envia el estado activo/inactivo (no la cuenta completa, para no pisar
     *   datos que el usuario cambio en su equipo).
     * horaTelefono: solo los cambios guardados sin conexion viajan con la hora del telefono.
     */
    private suspend fun enviarUsuario(u: UsuarioEntity, horaTelefono: Boolean): Boolean = runCatching {
        val hora = if (horaTelefono) u.actualizadoEn else SIN_HORA
        if (u.id < 0) {
            val idServidor = try {
                api.crearUsuario(u.toDto().copy(id = null, actualizadoEn = hora)).id
            } catch (e: HttpException) {
                if (e.code() != 409) throw e
                val mismaCuenta = api.listarUsuarios().firstOrNull {
                    it.email.equals(u.email, ignoreCase = true) && it.rut == u.rut
                }
                if (mismaCuenta == null) {
                    usuarioDao.marcarRechazado(u.id, MOTIVO_DUPLICADO)
                    return true
                }
                mismaCuenta.id
            } ?: return false
            if (usuarioDao.obtenerPorId(idServidor) != null) {
                usuarioDao.reasignarTrasladosATecnico(u.id, idServidor)
                usuarioDao.eliminarPorId(u.id)
            } else {
                try {
                    usuarioDao.cambiarIdTemporal(u.id, idServidor)
                } catch (_: Exception) {
                    // Si hay traslados referenciando el id temporal (FK sin CASCADE), liberamos indices unicos y reasignamos
                    usuarioDao.liberarUnicosTemporales(u.id, "__tmp_${u.id}", "__tmp_${u.id}@tmp")
                    usuarioDao.insertar(u.copy(id = idServidor, pendienteSync = false))
                    usuarioDao.reasignarTrasladosATecnico(u.id, idServidor)
                    usuarioDao.eliminarPorId(u.id)
                }
            }
        } else {
            val remoto = api.cambiarEstado(u.id, EstadoRequestDto(u.activo, hora))
            if (horaTelefono && remoto.actualizadoEn > u.actualizadoEn && remoto.activo != u.activo) {
                usuarioDao.actualizar(u.copy(activo = remoto.activo, actualizadoEn = remoto.actualizadoEn, pendienteSync = false))
            } else {
                usuarioDao.marcarSincronizado(u.id, u.actualizadoEn)
            }
        }
        true
    }.getOrDefault(false)

    /** Envia las cuentas guardadas sin conexion. Devuelve cuantas llegaron al servidor. */
    suspend fun enviarPendientes(): Int = withContext(ioDispatcher) {
        runCatching { usuarioDao.obtenerPendientesSync() }.getOrDefault(emptyList())
            .count { enviarUsuario(it, horaTelefono = true) }
    }

    suspend fun sincronizarDesdeRemoto() = withContext(ioDispatcher) {
        val remotos = runCatching { api.listarUsuarios() }.getOrNull() ?: return@withContext
        for (dto in remotos) {
            val entidad = dto.toEntity()
            val existente = usuarioDao.obtenerPorEmail(entidad.email)
                ?: usuarioDao.obtenerPorRut(entidad.rut)
                ?: if (entidad.id > 0L) usuarioDao.obtenerPorId(entidad.id) else null
            if (existente != null) {
                // Con un cambio local aun no enviado, o una cuenta temporal creada sin conexion
                // (id negativo, enviada o rechazada), se respeta la version del telefono
                if (existente.pendienteSync || existente.id < 0) continue
                // El servidor no envia la clave: se conserva la que ya estaba en el telefono
                usuarioDao.actualizar(entidad.copy(id = existente.id, hashClave = existente.hashClave))
            } else {
                runCatching { usuarioDao.insertar(entidad) }
            }
        }
    }

    companion object {
        /** 0 = "usa la hora del servidor" (cambio hecho con red). */
        const val SIN_HORA = 0L
        const val MOTIVO_DUPLICADO = "El servidor rechazó la cuenta: el RUT o el correo ya están registrados."
    }
}
