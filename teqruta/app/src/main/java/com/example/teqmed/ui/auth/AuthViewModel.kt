package com.example.teqmed.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.teqmed.data.local.RolDao
import com.example.teqmed.data.local.RolPermisoDao
import com.example.teqmed.data.local.SessionManager
import com.example.teqmed.data.local.UsuarioDao
import com.example.teqmed.data.local.UsuarioSesion
import com.example.teqmed.data.repository.ResultadoLoginRemoto
import com.example.teqmed.data.repository.UsuarioRepository
import com.example.teqmed.domain.model.CodigoRol
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel que orquesta la autenticación reactiva del usuario (HU01, HU02, HU03, HU04).
 * Cero validación en la UI: delega en ValidadorLogin y expone errores en AuthUiState.
 */
class AuthViewModel(
    private val usuarioDao: UsuarioDao,
    private val rolDao: RolDao,
    private val rolPermisoDao: RolPermisoDao,
    private val sessionManager: SessionManager,
    private val usuarioRepo: UsuarioRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(AuthUiState())
    val uiState: StateFlow<AuthUiState> = _uiState.asStateFlow()

    fun onEmailChange(nuevoEmail: String) {
        _uiState.update { current ->
            current.copy(email = nuevoEmail, emailError = null, errorGeneral = null)
        }
    }

    fun onClaveChange(nuevaClave: String) {
        _uiState.update { current ->
            current.copy(clave = nuevaClave, claveError = null, errorGeneral = null)
        }
    }

    fun iniciarSesion() {
        val validado = _uiState.value.validar()
        _uiState.value = validado

        if (!validado.formularioValido) return

        viewModelScope.launch {
            _uiState.update { it.copy(cargando = true, errorGeneral = null) }
            try {
                val emailTrim = validado.email.trim().lowercase()
                val claveTrim = validado.clave.trim()

                // 1. Primero se valida en ms-usuarios. Si responde, el servidor manda.
                when (usuarioRepo?.loginRemoto(emailTrim, claveTrim)) {
                    ResultadoLoginRemoto.CREDENCIALES_INVALIDAS -> {
                        _uiState.update { it.copy(cargando = false, errorGeneral = "Correo o contraseña incorrectos") }
                        return@launch
                    }
                    ResultadoLoginRemoto.CUENTA_INACTIVA -> {
                        _uiState.update {
                            it.copy(cargando = false, errorGeneral = "Esta cuenta ha sido desactivada. Contacte a la administración.")
                        }
                        return@launch
                    }
                    // OK: Room ya quedo actualizado. SIN_CONEXION o sin repo: modo offline con Room.
                    else -> Unit
                }

                // 2. Datos de la cuenta desde Room (tambien sirve de login offline en terreno)
                val usuario = usuarioDao.autenticar(emailTrim, claveTrim)

                if (usuario == null) {
                    _uiState.update {
                        it.copy(
                            cargando = false,
                            errorGeneral = "Correo o contraseña incorrectos"
                        )
                    }
                    return@launch
                }

                // Verificación de cuenta activa (Baja lógica - RF-35)
                if (!usuario.activo) {
                    _uiState.update {
                        it.copy(
                            cargando = false,
                            errorGeneral = "Esta cuenta ha sido desactivada. Contacte a la administración."
                        )
                    }
                    return@launch
                }

                // Resolución de Rol RBAC desde la base de datos (RF-37)
                val rolEntity = rolDao.obtenerPorId(usuario.rolId)
                val codigoRol = try {
                    CodigoRol.valueOf(rolEntity?.codigo ?: CodigoRol.TECNICO.name)
                } catch (_: Exception) {
                    CodigoRol.TECNICO
                }

                // Cargar permisos activos asignados al rol en la base de datos (RF-37)
                val permisosLista = rolPermisoDao.obtenerCodigosPermisosDeRol(usuario.rolId)
                val permisosSet = permisosLista.toSet()

                val sesion = UsuarioSesion(
                    id = usuario.id,
                    rut = usuario.rut,
                    nombre = usuario.nombre,
                    email = usuario.email,
                    rol = codigoRol,
                    consentimientoGps = usuario.consentimientoUbicacion,
                    permisos = permisosSet
                )

                // Guardado de sesión persistente (HU02, HU04)
                sessionManager.guardarSesion(
                    id = usuario.id,
                    rut = usuario.rut,
                    nombre = usuario.nombre,
                    email = usuario.email,
                    rol = codigoRol,
                    consentimientoGps = usuario.consentimientoUbicacion,
                    permisos = permisosSet
                )

                _uiState.update {
                    it.copy(cargando = false, usuarioAutenticado = sesion)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        cargando = false,
                        errorGeneral = "Error de conexión con la base de datos: ${e.message}"
                    )
                }
            }
        }
    }

    fun cerrarSesion() {
        sessionManager.cerrarSesion()
        _uiState.value = AuthUiState()
    }
}
