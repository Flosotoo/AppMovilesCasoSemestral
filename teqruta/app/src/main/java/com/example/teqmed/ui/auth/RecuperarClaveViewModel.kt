package com.example.teqmed.ui.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.teqmed.data.repository.ResultadoCuenta
import com.example.teqmed.data.repository.UsuarioRepository
import com.example.teqmed.domain.validator.ValidadorUsuario
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class RecuperarClaveUiState(
    val rut: String = "",
    val rutError: String? = null,
    val email: String = "",
    val emailError: String? = null,
    val claveNueva: String = "",
    val claveNuevaError: String? = null,
    val confirmacion: String = "",
    val confirmacionError: String? = null,
    val cargando: Boolean = false,
    val errorGeneral: String? = null,
    val claveCambiada: Boolean = false
)

/**
 * Recuperacion de contraseña: el usuario se identifica con su RUT y su correo
 * (deben ser de la misma cuenta) y define una clave nueva.
 */
class RecuperarClaveViewModel(private val usuarioRepo: UsuarioRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(RecuperarClaveUiState())
    val uiState: StateFlow<RecuperarClaveUiState> = _uiState.asStateFlow()

    fun onRutChange(v: String) = _uiState.update { it.copy(rut = v, rutError = null, errorGeneral = null) }
    fun onEmailChange(v: String) = _uiState.update { it.copy(email = v, emailError = null, errorGeneral = null) }
    fun onClaveNuevaChange(v: String) = _uiState.update { it.copy(claveNueva = v, claveNuevaError = null, errorGeneral = null) }
    fun onConfirmacionChange(v: String) = _uiState.update { it.copy(confirmacion = v, confirmacionError = null, errorGeneral = null) }

    fun recuperar() {
        val s = _uiState.value
        val validado = s.copy(
            rutError = ValidadorUsuario.validarRut(s.rut).mensajeError,
            emailError = ValidadorUsuario.validarEmail(s.email).mensajeError,
            claveNuevaError = ValidadorUsuario.validarClaveNueva(s.claveNueva).mensajeError,
            confirmacionError = ValidadorUsuario.validarConfirmacion(s.claveNueva, s.confirmacion).mensajeError
        )
        val hayErrores = listOf(
            validado.rutError, validado.emailError, validado.claveNuevaError, validado.confirmacionError
        ).any { it != null }
        if (hayErrores) {
            _uiState.value = validado
            return
        }
        _uiState.value = validado.copy(cargando = true, errorGeneral = null)
        viewModelScope.launch {
            val resultado = usuarioRepo.recuperarClave(s.rut.trim(), s.email.trim().lowercase(), s.claveNueva.trim())
            _uiState.update {
                it.copy(
                    cargando = false,
                    claveCambiada = resultado == ResultadoCuenta.OK,
                    errorGeneral = resultado.mensajeError()
                )
            }
        }
    }
}
