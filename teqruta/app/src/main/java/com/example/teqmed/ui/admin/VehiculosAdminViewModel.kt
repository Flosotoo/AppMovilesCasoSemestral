package com.example.teqmed.ui.admin

import android.database.sqlite.SQLiteConstraintException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.teqmed.data.local.VehiculoDao
import com.example.teqmed.data.local.VehiculoEntity
import com.example.teqmed.data.repository.MaestroRepository
import com.example.teqmed.domain.validator.ValidadorVehiculo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FormularioVehiculoState(
    val patente: String = "",
    val patenteError: String? = null,
    val marca: String = "",
    val marcaError: String? = null,
    val modelo: String = "",
    val modeloError: String? = null,
    val propiedad: String = "EMPRESA",
    val tipoCombustible: String = "DIESEL",
    val rendimientoKmL: String = "",
    val rendimientoKmLError: String? = null
) {
    val esValido: Boolean
        get() = patente.isNotBlank() &&
                marca.isNotBlank() &&
                modelo.isNotBlank() &&
                rendimientoKmL.isNotBlank() &&
                patenteError == null &&
                marcaError == null &&
                modeloError == null &&
                rendimientoKmLError == null

    fun validar(): FormularioVehiculoState {
        val rPat = ValidadorVehiculo.validarPatente(patente)
        val rMar = ValidadorVehiculo.validarTexto(marca, "Marca")
        val rMod = ValidadorVehiculo.validarTexto(modelo, "Modelo")
        val rRen = ValidadorVehiculo.validarRendimiento(rendimientoKmL)

        return copy(
            patenteError = rPat.mensajeError,
            marcaError = rMar.mensajeError,
            modeloError = rMod.mensajeError,
            rendimientoKmLError = rRen.mensajeError
        )
    }
}

data class VehiculosAdminUiState(
    val vehiculos: List<VehiculoEntity> = emptyList(),
    val mostrandoDialogoCrear: Boolean = false,
    val vehiculoEditandoPatente: String? = null,
    val formulario: FormularioVehiculoState = FormularioVehiculoState(),
    val errorGeneral: String? = null
)

class VehiculosAdminViewModel(
    private val vehiculoDao: VehiculoDao,
    private val maestroRepo: MaestroRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(VehiculosAdminUiState())
    val uiState: StateFlow<VehiculosAdminUiState> = _uiState.asStateFlow()

    init {
        observarVehiculos()
    }

    private fun observarVehiculos() {
        viewModelScope.launch {
            vehiculoDao.obtenerTodos().collect { lista ->
                _uiState.update { it.copy(vehiculos = lista) }
            }
        }
    }

    fun abrirDialogoCrear() {
        _uiState.update {
            it.copy(mostrandoDialogoCrear = true, vehiculoEditandoPatente = null, formulario = FormularioVehiculoState(), errorGeneral = null)
        }
    }

    fun abrirDialogoEditar(vehiculo: VehiculoEntity) {
        _uiState.update {
            it.copy(
                mostrandoDialogoCrear = true,
                vehiculoEditandoPatente = vehiculo.patente,
                formulario = FormularioVehiculoState(
                    patente = vehiculo.patente,
                    marca = vehiculo.marca,
                    modelo = vehiculo.modelo,
                    propiedad = vehiculo.propiedad,
                    tipoCombustible = vehiculo.tipoCombustible,
                    rendimientoKmL = vehiculo.rendimientoKmL.toString()
                ),
                errorGeneral = null
            )
        }
    }

    fun cerrarDialogoCrear() {
        _uiState.update { it.copy(mostrandoDialogoCrear = false, vehiculoEditandoPatente = null) }
    }

    fun onFormPatenteChange(v: String) = _uiState.update { it.copy(formulario = it.formulario.copy(patente = v, patenteError = null)) }
    fun onFormMarcaChange(v: String) = _uiState.update { it.copy(formulario = it.formulario.copy(marca = v, marcaError = null)) }
    fun onFormModeloChange(v: String) = _uiState.update { it.copy(formulario = it.formulario.copy(modelo = v, modeloError = null)) }
    fun onFormPropiedadChange(v: String) = _uiState.update { it.copy(formulario = it.formulario.copy(propiedad = v)) }
    fun onFormCombustibleChange(v: String) = _uiState.update { it.copy(formulario = it.formulario.copy(tipoCombustible = v)) }
    fun onFormRendimientoChange(v: String) = _uiState.update { it.copy(formulario = it.formulario.copy(rendimientoKmL = v, rendimientoKmLError = null)) }

    fun cambiarEstadoActivo(patente: String, nuevoActivo: Boolean) {
        viewModelScope.launch {
            if (maestroRepo != null) maestroRepo.cambiarEstadoVehiculo(patente, nuevoActivo)
            else vehiculoDao.cambiarEstado(patente, nuevoActivo)
        }
    }

    fun eliminarVehiculo(vehiculo: VehiculoEntity) {
        viewModelScope.launch {
            try {
                if (maestroRepo != null) maestroRepo.eliminarVehiculo(vehiculo)
                else vehiculoDao.eliminar(vehiculo)
                _uiState.update { it.copy(errorGeneral = null) }
            } catch (_: SQLiteConstraintException) {
                _uiState.update {
                    it.copy(errorGeneral = "No se puede eliminar '${vehiculo.patente}' porque tiene traslados históricos asociados. Use el interruptor para desactivarlo.")
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorGeneral = "Error al eliminar vehículo: ${e.message}") }
            }
        }
    }

    fun guardarNuevoVehiculo() {
        val formValidado = _uiState.value.formulario.validar()
        _uiState.update { it.copy(formulario = formValidado) }

        if (!formValidado.esValido) return

        val editandoPatente = _uiState.value.vehiculoEditandoPatente
        viewModelScope.launch {
            try {
                val entidad = VehiculoEntity(
                    patente = (editandoPatente ?: formValidado.patente).trim().uppercase(),
                    marca = formValidado.marca.trim(),
                    modelo = formValidado.modelo.trim(),
                    propiedad = formValidado.propiedad,
                    tipoCombustible = formValidado.tipoCombustible,
                    rendimientoKmL = formValidado.rendimientoKmL.toDouble(),
                    activo = true
                )
                if (editandoPatente != null) {
                    if (maestroRepo != null) maestroRepo.editarVehiculo(entidad) else vehiculoDao.actualizar(entidad)
                } else {
                    if (maestroRepo != null) maestroRepo.crearVehiculo(entidad) else vehiculoDao.insertar(entidad)
                }
                _uiState.update { it.copy(mostrandoDialogoCrear = false, vehiculoEditandoPatente = null, errorGeneral = null) }
            } catch (e: Exception) {
                _uiState.update { it.copy(errorGeneral = "Error al guardar vehículo: ${e.message}") }
            }
        }
    }
}
