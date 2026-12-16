package com.example.teqmed.ui.perfil

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.teqmed.data.local.SessionManager
import com.example.teqmed.data.repository.ResultadoCuenta
import com.example.teqmed.data.repository.UsuarioRepository
import com.example.teqmed.domain.validator.ValidadorLogin
import com.example.teqmed.domain.validator.ValidadorUsuario
import com.example.teqmed.ui.auth.mensajeError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PerfilUiState(
    val rut: String = "",
    val rol: String = "",
    val nombre: String = "",
    val nombreError: String? = null,
    val email: String = "",
    val emailError: String? = null,
    val claveActual: String = "",
    val claveActualError: String? = null,
    val claveNueva: String = "",
    val claveNuevaError: String? = null,
    val confirmacion: String = "",
    val confirmacionError: String? = null,
    val cargando: Boolean = false,
    val errorGeneral: String? = null,
    val mensajeExito: String? = null
)

/**
 * Modificacion de perfil del usuario con sesion iniciada: nombre, correo y (opcional) la clave.
 * Siempre pide la clave actual. Al guardar deja la sesion al dia para que la barra superior
 * muestre el nombre nuevo.
 */
class PerfilViewModel(
    private val usuarioRepo: UsuarioRepository,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(PerfilUiState())
    val uiState: StateFlow<PerfilUiState> = _uiState.asStateFlow()

    init {
        sessionManager.sesionActiva.value?.let { sesion ->
            _uiState.value = PerfilUiState(
                rut = sesion.rut,
                rol = sesion.rol.name,
                nombre = sesion.nombre,
                email = sesion.email
            )
        }
    }

    fun onNombreChange(v: String) = _uiState.update { it.copy(nombre = v, nombreError = null, errorGeneral = null, mensajeExito = null) }
    fun onEmailChange(v: String) = _uiState.update { it.copy(email = v, emailError = null, errorGeneral = null, mensajeExito = null) }
    fun onClaveActualChange(v: String) = _uiState.update { it.copy(claveActual = v, claveActualError = null, errorGeneral = null, mensajeExito = null) }
    fun onClaveNuevaChange(v: String) = _uiState.update { it.copy(claveNueva = v, claveNuevaError = null, errorGeneral = null, mensajeExito = null) }
    fun onConfirmacionChange(v: String) = _uiState.update { it.copy(confirmacion = v, confirmacionError = null, errorGeneral = null, mensajeExito = null) }

    fun guardar() {
        val sesion = sessionManager.sesionActiva.value ?: return
        val s = _uiState.value
        val cambiaClave = s.claveNueva.isNotBlank() || s.confirmacion.isNotBlank()
        val validado = s.copy(
            nombreError = ValidadorUsuario.validarNombre(s.nombre).mensajeError,
            emailError = ValidadorUsuario.validarEmail(s.email).mensajeError,
            claveActualError = ValidadorLogin.validarClave(s.claveActual).mensajeError,
            claveNuevaError = if (cambiaClave) ValidadorUsuario.validarClaveNueva(s.claveNueva).mensajeError else null,
            confirmacionError = if (cambiaClave) ValidadorUsuario.validarConfirmacion(s.claveNueva, s.confirmacion).mensajeError else null
        )
        val hayErrores = listOf(
            validado.nombreError, validado.emailError, validado.claveActualError,
            validado.claveNuevaError, validado.confirmacionError
        ).any { it != null }
        if (hayErrores) {
            _uiState.value = validado
            return
        }
        _uiState.value = validado.copy(cargando = true, errorGeneral = null, mensajeExito = null)
        viewModelScope.launch {
            val nombre = s.nombre.trim()
            val email = s.email.trim().lowercase()
            val resultado = usuarioRepo.actualizarPerfil(
                id = sesion.id,
                nombre = nombre,
                email = email,
                claveActual = s.claveActual.trim(),
                claveNueva = if (cambiaClave) s.claveNueva.trim() else ""
            )
            if (resultado == ResultadoCuenta.OK) {
                sessionManager.actualizarPerfil(nombre, email)
                _uiState.update {
                    it.copy(
                        cargando = false,
                        claveActual = "",
                        claveNueva = "",
                        confirmacion = "",
                        mensajeExito = "Perfil actualizado"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        cargando = false,
                        claveActualError = if (resultado == ResultadoCuenta.CLAVE_INCORRECTA) resultado.mensajeError() else null,
                        errorGeneral = if (resultado == ResultadoCuenta.CLAVE_INCORRECTA) null else resultado.mensajeError()
                    )
                }
            }
        }
    }
}
