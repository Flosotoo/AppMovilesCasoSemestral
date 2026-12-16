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

data class RegistroUiState(
    val rut: String = "",
    val rutError: String? = null,
    val nombre: String = "",
    val nombreError: String? = null,
    val email: String = "",
    val emailError: String? = null,
    val clave: String = "",
    val claveError: String? = null,
    val confirmacion: String = "",
    val confirmacionError: String? = null,
    val cargando: Boolean = false,
    val errorGeneral: String? = null,
    val registrado: Boolean = false
)

/**
 * Registro de usuario desde el login. Las reglas de cada campo estan en ValidadorUsuario
 * (capa domain); la pantalla solo muestra el estado.
 */
class RegistroViewModel(private val usuarioRepo: UsuarioRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(RegistroUiState())
    val uiState: StateFlow<RegistroUiState> = _uiState.asStateFlow()

    fun onRutChange(v: String) = _uiState.update { it.copy(rut = v, rutError = null, errorGeneral = null) }
    fun onNombreChange(v: String) = _uiState.update { it.copy(nombre = v, nombreError = null, errorGeneral = null) }
    fun onEmailChange(v: String) = _uiState.update { it.copy(email = v, emailError = null, errorGeneral = null) }
    fun onClaveChange(v: String) = _uiState.update { it.copy(clave = v, claveError = null, errorGeneral = null) }
    fun onConfirmacionChange(v: String) = _uiState.update { it.copy(confirmacion = v, confirmacionError = null, errorGeneral = null) }

    fun registrar() {
        val s = _uiState.value
        val validado = s.copy(
            rutError = ValidadorUsuario.validarRut(s.rut).mensajeError,
            nombreError = ValidadorUsuario.validarNombre(s.nombre).mensajeError,
            emailError = ValidadorUsuario.validarEmail(s.email).mensajeError,
            claveError = ValidadorUsuario.validarClaveNueva(s.clave).mensajeError,
            confirmacionError = ValidadorUsuario.validarConfirmacion(s.clave, s.confirmacion).mensajeError
        )
        val hayErrores = listOf(
            validado.rutError, validado.nombreError, validado.emailError,
            validado.claveError, validado.confirmacionError
        ).any { it != null }
        if (hayErrores) {
            _uiState.value = validado
            return
        }
        _uiState.value = validado.copy(cargando = true, errorGeneral = null)
        viewModelScope.launch {
            val resultado = usuarioRepo.registrar(
                rut = s.rut.trim(),
                nombre = s.nombre.trim(),
                email = s.email.trim().lowercase(),
                clave = s.clave.trim()
            )
            _uiState.update {
                it.copy(
                    cargando = false,
                    registrado = resultado == ResultadoCuenta.OK,
                    errorGeneral = resultado.mensajeError()
                )
            }
        }
    }
}
