package com.example.teqmed.ui.admin

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.teqmed.data.local.ParametroSistemaDao
import com.example.teqmed.data.local.ParametroSistemaEntity
import com.example.teqmed.data.remote.TipoCambioRetrofitService
import com.example.teqmed.data.repository.MaestroRepository
import com.example.teqmed.data.repository.TarifaCombustibleRepository
import com.example.teqmed.domain.model.TipoParametro
import com.example.teqmed.domain.validator.ValidadorParametro
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class IndicadoresEconomicosUi(
    val dolarClp: Double,
    val euroClp: Double,
    val realClp: Double,
    val fechaActualizacion: String = ""
)

data class ParametrosAdminUiState(
    // Precios en CLP/L por combustible. precioLitro es el de gasolina 93.
    val precioLitro: String = "1240",
    val precioLitroError: String? = null,
    val precioLitro95: String = "1290",
    val precioLitro95Error: String? = null,
    val precioLitro97: String = "1340",
    val precioLitro97Error: String? = null,
    val precioLitroDiesel: String = "1010",
    val precioLitroDieselError: String? = null,
    val umbralPct: String = "10.0",
    val umbralPctError: String? = null,
    val umbralKm: String = "5.0",
    val umbralKmError: String? = null,
    val fuentePrecio: String = "",
    val cargando: Boolean = false,
    val mensajeExito: String? = null,
    val errorGeneral: String? = null,
    val indicadoresExternos: IndicadoresEconomicosUi? = null,
    val cargandoApiExterna: Boolean = false,
    val errorApiExterna: String? = null
)

class ParametrosAdminViewModel(
    private val parametroDao: ParametroSistemaDao,
    private val tarifaRepo: TarifaCombustibleRepository,
    private val tipoCambioService: TipoCambioRetrofitService? = null,
    private val maestroRepo: MaestroRepository? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(ParametrosAdminUiState())
    val uiState: StateFlow<ParametrosAdminUiState> = _uiState.asStateFlow()

    init {
        cargarParametros()
    }

    private fun cargarParametros() {
        viewModelScope.launch {
            _uiState.update { it.copy(cargando = true) }
            try {
                val pCombustible = parametroDao.obtenerPorTipo(TipoParametro.PRECIO_COMBUSTIBLE_LITRO_CNE.name)
                val p95 = parametroDao.obtenerPorTipo(TipoParametro.PRECIO_LITRO_GASOLINA_95.name)
                val p97 = parametroDao.obtenerPorTipo(TipoParametro.PRECIO_LITRO_GASOLINA_97.name)
                val pDiesel = parametroDao.obtenerPorTipo(TipoParametro.PRECIO_LITRO_DIESEL.name)
                val pUmbralPct = parametroDao.obtenerPorTipo(TipoParametro.UMBRAL_DESVIACION_PORCENTAJE.name)
                val pUmbralKm = parametroDao.obtenerPorTipo(TipoParametro.UMBRAL_DESVIACION_KM_ABSOLUTO.name)

                _uiState.update {
                    it.copy(
                        precioLitro = pCombustible?.valor?.toInt()?.toString() ?: "1240",
                        precioLitro95 = p95?.valor?.toInt()?.toString() ?: it.precioLitro95,
                        precioLitro97 = p97?.valor?.toInt()?.toString() ?: it.precioLitro97,
                        precioLitroDiesel = pDiesel?.valor?.toInt()?.toString() ?: it.precioLitroDiesel,
                        fuentePrecio = pCombustible?.fuenteReferencia ?: "Tarifa local",
                        umbralPct = pUmbralPct?.valor?.toString() ?: "10.0",
                        umbralKm = pUmbralKm?.valor?.toString() ?: "5.0",
                        cargando = false
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(cargando = false, errorGeneral = "Error al cargar parámetros: ${e.message}") }
            }
        }
    }

    fun onPrecioLitroChange(valor: String) {
        _uiState.update { it.copy(precioLitro = valor, precioLitroError = null, mensajeExito = null, errorGeneral = null) }
    }

    fun onPrecioLitro95Change(valor: String) {
        _uiState.update { it.copy(precioLitro95 = valor, precioLitro95Error = null, mensajeExito = null, errorGeneral = null) }
    }

    fun onPrecioLitro97Change(valor: String) {
        _uiState.update { it.copy(precioLitro97 = valor, precioLitro97Error = null, mensajeExito = null, errorGeneral = null) }
    }

    fun onPrecioLitroDieselChange(valor: String) {
        _uiState.update { it.copy(precioLitroDiesel = valor, precioLitroDieselError = null, mensajeExito = null, errorGeneral = null) }
    }

    fun onUmbralPctChange(valor: String) {
        _uiState.update { it.copy(umbralPct = valor, umbralPctError = null, mensajeExito = null, errorGeneral = null) }
    }

    fun onUmbralKmChange(valor: String) {
        _uiState.update { it.copy(umbralKm = valor, umbralKmError = null, mensajeExito = null, errorGeneral = null) }
    }

    fun guardarParametros() {
        val actual = _uiState.value
        val errPrecio = ValidadorParametro.validarPrecioLitro(actual.precioLitro)
        val err95 = ValidadorParametro.validarPrecioLitro(actual.precioLitro95)
        val err97 = ValidadorParametro.validarPrecioLitro(actual.precioLitro97)
        val errDiesel = ValidadorParametro.validarPrecioLitro(actual.precioLitroDiesel)
        val errPct = ValidadorParametro.validarUmbralPorcentaje(actual.umbralPct)
        val errKm = ValidadorParametro.validarUmbralKmAbsoluto(actual.umbralKm)

        val todosValidos = listOf(errPrecio, err95, err97, errDiesel, errPct, errKm).all { it.esExitoso }
        if (!todosValidos) {
            _uiState.update {
                it.copy(
                    precioLitroError = errPrecio.mensajeError,
                    precioLitro95Error = err95.mensajeError,
                    precioLitro97Error = err97.mensajeError,
                    precioLitroDieselError = errDiesel.mensajeError,
                    umbralPctError = errPct.mensajeError,
                    umbralKmError = errKm.mensajeError
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(cargando = true, errorGeneral = null, mensajeExito = null) }
            try {
                val precio = actual.precioLitro.trim().toDouble()
                val pct = actual.umbralPct.trim().toDouble()
                val km = actual.umbralKm.trim().toDouble()

                var enviados = 0
                enviados += actualizarOInsertarParametro(
                    TipoParametro.PRECIO_COMBUSTIBLE_LITRO_CNE.name,
                    precio,
                    "Ajuste Manual Administrador"
                )
                enviados += actualizarOInsertarParametro(
                    TipoParametro.PRECIO_LITRO_GASOLINA_95.name,
                    actual.precioLitro95.trim().toDouble(),
                    "Ajuste Manual Administrador"
                )
                enviados += actualizarOInsertarParametro(
                    TipoParametro.PRECIO_LITRO_GASOLINA_97.name,
                    actual.precioLitro97.trim().toDouble(),
                    "Ajuste Manual Administrador"
                )
                enviados += actualizarOInsertarParametro(
                    TipoParametro.PRECIO_LITRO_DIESEL.name,
                    actual.precioLitroDiesel.trim().toDouble(),
                    "Ajuste Manual Administrador"
                )
                enviados += actualizarOInsertarParametro(
                    TipoParametro.UMBRAL_DESVIACION_PORCENTAJE.name,
                    pct,
                    "Norma Operacional TEQMED SpA"
                )
                enviados += actualizarOInsertarParametro(
                    TipoParametro.UMBRAL_DESVIACION_KM_ABSOLUTO.name,
                    km,
                    "Norma Operacional TEQMED SpA"
                )

                _uiState.update {
                    it.copy(
                        cargando = false,
                        fuentePrecio = "Ajuste Manual Administrador",
                        mensajeExito = if (enviados == 6)
                            "Parámetros actualizados exitosamente. Se aplicarán a los nuevos traslados."
                        else
                            "Parámetros guardados en el teléfono. Sin conexión con el servidor: se enviarán automáticamente al volver la red."
                    )
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(cargando = false, errorGeneral = "Error al guardar: ${e.message}") }
            }
        }
    }

    fun sincronizarConCneOnline() {
        viewModelScope.launch {
            _uiState.update { it.copy(cargando = true, errorGeneral = null, mensajeExito = null) }
            try {
                val resultado = tarifaRepo.sincronizarConCneOnline()
                // Los otros tres precios quedaron actualizados en Room: se leen de ahi
                val p95 = parametroDao.obtenerPorTipo(TipoParametro.PRECIO_LITRO_GASOLINA_95.name)
                val p97 = parametroDao.obtenerPorTipo(TipoParametro.PRECIO_LITRO_GASOLINA_97.name)
                val pDiesel = parametroDao.obtenerPorTipo(TipoParametro.PRECIO_LITRO_DIESEL.name)
                _uiState.update {
                    it.copy(
                        cargando = false,
                        precioLitro = resultado.precioLitro.toInt().toString(),
                        precioLitro95 = p95?.valor?.toInt()?.toString() ?: it.precioLitro95,
                        precioLitro97 = p97?.valor?.toInt()?.toString() ?: it.precioLitro97,
                        precioLitroDiesel = pDiesel?.valor?.toInt()?.toString() ?: it.precioLitroDiesel,
                        fuentePrecio = TarifaCombustibleRepository.FUENTE_SERVIDOR,
                        mensajeExito = "Precios sincronizados con el servidor (gasolina 93: $%,d CLP/L)".format(resultado.precioLitro.toInt())
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        cargando = false,
                        errorGeneral = "No fue posible conectar con el servidor. Se mantiene la tarifa configurada localmente."
                    )
                }
            }
        }
    }

    /**
     * Consulta los tipos de cambio globales desde la API externa open.er-api.com via Retrofit
     * exponiendolos solo en UiState sin alterar Room ni los microservicios propios (IE 3.1.4).
     * Es solo informativo: el precio del combustible se maneja en CLP y no depende del dolar.
     */
    fun consultarIndicadoresExternos() {
        val service = tipoCambioService ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(cargandoApiExterna = true, errorApiExterna = null) }
            try {
                val dto = service.consultarTiposDeCambio()
                val tasas = dto.rates.orEmpty()
                val clp = tasas["CLP"] ?: 0.0
                val eur = tasas["EUR"] ?: 0.0
                val brl = tasas["BRL"] ?: 0.0
                if (clp <= 0.0) {
                    _uiState.update {
                        it.copy(
                            cargandoApiExterna = false,
                            errorApiExterna = "Respuesta sin tasa CLP desde open.er-api.com"
                        )
                    }
                } else {
                    val euroClp = if (eur > 0.0) clp / eur else 0.0
                    val realClp = if (brl > 0.0) clp / brl else 0.0
                    _uiState.update {
                        it.copy(
                            cargandoApiExterna = false,
                            indicadoresExternos = IndicadoresEconomicosUi(
                                dolarClp = clp,
                                euroClp = euroClp,
                                realClp = realClp,
                                fechaActualizacion = dto.timeLastUpdateUtc.orEmpty()
                            ),
                            errorApiExterna = null
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        cargandoApiExterna = false,
                        errorApiExterna = "API externa sin conexión (${e.message ?: "timeout"})"
                    )
                }
            }
        }
    }

    /** Devuelve 1 si el cambio llego al servidor (o no hay servidor configurado) y 0 si quedo pendiente. */
    private suspend fun actualizarOInsertarParametro(tipo: String, valor: Double, fuente: String): Int {
        if (maestroRepo != null) {
            return if (maestroRepo.actualizarParametro(tipo, valor, fuente)) 1 else 0
        }
        val existente = parametroDao.obtenerPorTipo(tipo)
        if (existente != null) {
            parametroDao.actualizar(
                existente.copy(
                    valor = valor,
                    fuenteReferencia = fuente,
                    fechaActualizacion = System.currentTimeMillis()
                )
            )
        } else {
            parametroDao.insertar(
                ParametroSistemaEntity(
                    tipo = tipo,
                    valor = valor,
                    fuenteReferencia = fuente,
                    fechaActualizacion = System.currentTimeMillis()
                )
            )
        }
        return 1
    }
}
