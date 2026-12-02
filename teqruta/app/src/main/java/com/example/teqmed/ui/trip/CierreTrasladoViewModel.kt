package com.example.teqmed.ui.trip

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.teqmed.data.local.ParametroSistemaDao
import com.example.teqmed.data.local.PeajeDao
import com.example.teqmed.data.local.PeajeEntity
import com.example.teqmed.data.local.TrasladoDao
import com.example.teqmed.data.repository.TarifaCombustibleRepository
import com.example.teqmed.data.repository.TrasladoRepository
import com.example.teqmed.domain.calculo.CalculadoraCosto
import com.example.teqmed.domain.calculo.SolicitudCalculo
import com.example.teqmed.domain.model.ItemPeaje
import com.example.teqmed.domain.model.PropiedadVehiculo
import com.example.teqmed.domain.model.SentidoTraslado
import com.example.teqmed.domain.model.TipoParametro
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CierreTrasladoViewModel(
    private val trasladoId: String,
    private val odometroInicial: Double,
    private val distanciaOficialKm: Double,
    private val propiedadVehiculo: PropiedadVehiculo,
    private val rendimientoKmL: Double,
    private val sentido: SentidoTraslado = SentidoTraslado.IDA,
    private val tarifaRepo: TarifaCombustibleRepository? = null,
    private val parametroDao: ParametroSistemaDao? = null,
    private val trasladoDao: TrasladoDao? = null,
    private val peajeDao: PeajeDao? = null,
    private val trasladoRepo: TrasladoRepository? = null,
    /** Combustible del vehiculo (GASOLINA_93, GASOLINA_95, GASOLINA_97 o DIESEL): define el precio por litro. */
    private val tipoCombustible: String? = null,
    /** Comprime la foto (uri) a Base64 para enviarla al servidor (CameraHelper.comprimirABase64). */
    private val comprimirFoto: ((String) -> String?)? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CierreTrasladoUiState(
            odometroInicial = odometroInicial,
            distanciaOficialKm = distanciaOficialKm,
            sentido = sentido
        )
    )
    val uiState: StateFlow<CierreTrasladoUiState> = _uiState.asStateFlow()

    /** Fotos ya comprimidas de una correccion (uri -> Base64), por si el archivo ya no existe. */
    private var fotosPrevias: Map<String, String> = emptyMap()

    init {
        // Carga las tolerancias de desviacion configuradas para que la alerta en pantalla
        // use las mismas que el calculo al guardar
        viewModelScope.launch {
            val (pct, km) = leerUmbrales()
            _uiState.update { actual ->
                val conUmbrales = actual.copy(umbralPct = pct, umbralKm = km)
                if (actual.odometroFinal.isNotBlank()) conUmbrales.validar() else conUmbrales
            }
            cargarCorreccionSiCorresponde()
        }
    }

    /**
     * Si el jefe OBSERVO este traslado, se reabre con el odometro y los peajes que ya tenia,
     * para que el tecnico corrija lo necesario y lo reenvie.
     */
    private suspend fun cargarCorreccionSiCorresponde() {
        val actual = runCatching { trasladoDao?.obtenerPorId(trasladoId) }.getOrNull() ?: return
        if (actual.estado != "OBSERVADO") return
        val peajesGuardados = runCatching { peajeDao?.obtenerPorTraslado(trasladoId) }.getOrNull().orEmpty()
        // La foto original puede haberse borrado del cache del telefono: se guarda la version
        // comprimida que ya tenia para no perderla al reenviar
        fotosPrevias = peajesGuardados
            .filter { it.fotoUri.isNotBlank() && !it.fotoBase64.isNullOrBlank() }
            .associate { it.fotoUri to it.fotoBase64!! }
        _uiState.update { estado ->
            estado.copy(
                esCorreccion = true,
                comentarioObservacion = actual.comentarioResolucion,
                // Se muestra la ubicacion de llegada original: la correccion no la cambia
                latitudGpsFin = actual.latitudFin,
                longitudGpsFin = actual.longitudFin,
                capturandoGps = false,
                odometroFinal = actual.odometroFinal?.let { formatearOdometro(it) } ?: estado.odometroFinal,
                peajes = peajesGuardados.map { ItemPeaje(monto = it.monto.toString(), fotoUri = it.fotoUri.ifBlank { null }) }
            ).validar()
        }
    }

    private fun formatearOdometro(valor: Double): String =
        if (valor % 1.0 == 0.0) valor.toLong().toString() else valor.toString()

    /** Umbrales de Tarifas; si faltan (o no son validos) se usan los valores por defecto. */
    private suspend fun leerUmbrales(): Pair<Double, Double> {
        val pct = runCatching {
            parametroDao?.obtenerPorTipo(TipoParametro.UMBRAL_DESVIACION_PORCENTAJE.name)?.valor
        }.getOrNull()?.takeIf { it > 0 } ?: com.example.teqmed.domain.model.Desviacion.UMBRAL_PCT_DEFECTO
        val km = runCatching {
            parametroDao?.obtenerPorTipo(TipoParametro.UMBRAL_DESVIACION_KM_ABSOLUTO.name)?.valor
        }.getOrNull()?.takeIf { it > 0 } ?: com.example.teqmed.domain.model.Desviacion.UMBRAL_KM_ABSOLUTO
        return pct to km
    }

    fun onOdometroFinalChange(valor: String) {
        _uiState.update { it.copy(odometroFinal = valor).validar() }
    }

    /**
     * Añade un nuevo comprobante de peaje en blanco a la lista dinámica (HU18).
     */
    fun agregarPeaje() {
        _uiState.update { current ->
            val nuevaLista = current.peajes + ItemPeaje()
            current.copy(peajes = nuevaLista)
        }
    }

    /**
     * Elimina un comprobante de peaje y recalcula la sumatoria en tiempo real.
     */
    fun eliminarPeaje(peajeId: String) {
        _uiState.update { current ->
            val filtrada = current.peajes.filter { it.id != peajeId }
            current.copy(peajes = filtrada).validar()
        }
    }

    fun onMontoPeajeChange(peajeId: String, monto: String) {
        _uiState.update { current ->
            val actualizados = current.peajes.map { item ->
                if (item.id == peajeId) item.copy(monto = monto) else item
            }
            current.copy(peajes = actualizados).validar()
        }
    }

    fun onFotoPeajeCapturada(peajeId: String, uri: String) {
        _uiState.update { current ->
            val actualizados = current.peajes.map { item ->
                if (item.id == peajeId) item.copy(fotoUri = uri) else item
            }
            current.copy(peajes = actualizados).validar()
        }
    }

    fun onUbicacionGpsCapturada(lat: Double, lng: Double) {
        // En una correccion se conserva la ubicacion de llegada original (evidencia de presencia)
        if (_uiState.value.esCorreccion) return
        _uiState.update {
            it.copy(
                latitudGpsFin = lat,
                longitudGpsFin = lng,
                capturandoGps = false
            )
        }
    }

    /** El tecnico leyo el aviso de conflicto: vuelve a su bandeja. */
    fun confirmarAvisoConflicto() {
        _uiState.update { it.copy(avisoConflicto = null, trasladoCerradoExitoso = true) }
    }

    fun cerrarTraslado() {
        val validado = _uiState.value.validar()
        _uiState.value = validado

        if (!validado.formularioValido) return

        viewModelScope.launch {
            _uiState.update { it.copy(guardando = true, errorGeneral = null) }
            try {
                val odoFin = validado.odometroFinal.toDouble()
                val distanciaDeclarada = odoFin - odometroInicial
                val montoTotalPeajes = validado.totalPeajes

                // Si es la correccion de un OBSERVADO se conservan la hora, la ubicacion de
                // llegada y el precio congelado del cierre original
                val original = trasladoDao?.obtenerPorId(trasladoId)
                val esCorreccion = original?.estado == "OBSERVADO"
                val precioCongelado = original?.precioLitroAplicado?.takeIf { esCorreccion && it > 0.0 }

                // 1. Resuelve el precio (CLP/L) del combustible de ESTE vehiculo vía 2 niveles
                // (servidor -> Room). La formula es la misma para Empresa y Particular (RN02).
                val parametroPrecio = TipoParametro.precioPara(tipoCombustible).name
                val precioLitro = precioCongelado
                    ?: tarifaRepo?.obtenerPrecioLitroVigente(parametroPrecio)?.precioLitro
                    ?: parametroDao?.obtenerPorTipo(parametroPrecio)?.valor

                if (precioLitro == null || precioLitro <= 0.0) {
                    _uiState.update { it.copy(guardando = false, errorGeneral = "Tarifa de combustible no disponible en el sistema") }
                    return@launch
                }

                val (umbralPct, umbralKm) = leerUmbrales()

                // 2. Entrada al motor de cálculo algorítmico unificado (RN02)
                val solicitud = SolicitudCalculo(
                    kilometrosDeclarados = distanciaDeclarada,
                    distanciaOficialKm = distanciaOficialKm,
                    propiedad = propiedadVehiculo,
                    rendimientoKmL = rendimientoKmL,
                    montoPeaje = montoTotalPeajes,
                    precioLitroVigente = precioLitro,
                    umbralDesviacionPct = umbralPct,
                    umbralDesviacionKmAbsoluto = umbralKm
                )

                val resultadoCalculo = CalculadoraCosto.calcular(solicitud).getOrThrow()

                // 4. Persistir traslado consolidado en SQLite Room
                trasladoDao?.let { dao ->
                    val trasladoActual = dao.obtenerPorId(trasladoId)
                    if (trasladoActual != null) {
                        val ahora = System.currentTimeMillis()
                        val actualizado = trasladoActual.copy(
                            timestampFin = if (esCorreccion) trasladoActual.timestampFin ?: ahora else ahora,
                            odometroFinal = odoFin,
                            latitudFin = if (esCorreccion) trasladoActual.latitudFin else validado.latitudGpsFin,
                            longitudFin = if (esCorreccion) trasladoActual.longitudFin else validado.longitudGpsFin,
                            timestampGpsFin = if (esCorreccion) trasladoActual.timestampGpsFin else ahora,
                            montoPeajes = montoTotalPeajes,
                            costoTotal = resultadoCalculo.costoTotal,
                            precioLitroAplicado = precioLitro,
                            tarifaKmAplicada = resultadoCalculo.tarifaKmAplicada,
                            porcentajeDesviacion = resultadoCalculo.desviacion.porcentajeConSigno,
                            desviacionDetectada = resultadoCalculo.desviacion.superaUmbral,
                            // Si era OBSERVADO vuelve a FINALIZADO (conserva la observacion como
                            // historial, y asi el envio usa el endpoint de correccion)
                            estado = "FINALIZADO",
                            estadoSincronizacion = "PENDIENTE_OFFLINE"
                        )
                        dao.actualizar(actualizado)
                    }
                }

                // 5. Persistir cada peaje individual en la tabla relacional peajes (1:N)
                // La foto se comprime para que viaje al servidor y el jefe la vea en su telefono
                val compresor = comprimirFoto
                val entidadesPeaje = if (compresor == null) {
                    validado.peajes.map { item ->
                        val uri = item.fotoUri ?: ""
                        PeajeEntity(trasladoId = trasladoId, monto = item.montoNumerico, fotoUri = uri, fotoBase64 = fotosPrevias[uri])
                    }
                } else withContext(Dispatchers.IO) {
                    validado.peajes.map { item ->
                        val uri = item.fotoUri ?: ""
                        PeajeEntity(
                            trasladoId = trasladoId,
                            monto = item.montoNumerico,
                            fotoUri = uri,
                            // Si el archivo ya no existe se reusa la foto comprimida que ya tenia
                            fotoBase64 = if (uri.isNotBlank()) compresor(uri) ?: fotosPrevias[uri] else null
                        )
                    }
                }
                peajeDao?.let { pDao ->
                    pDao.eliminarPorTraslado(trasladoId)
                    if (entidadesPeaje.isNotEmpty()) {
                        pDao.insertarTodos(entidadesPeaje)
                    }
                }

                // 6. Sincronización inmediata hacia ms-traslados (:8083) si hay red
                trasladoDao?.obtenerPorId(trasladoId)?.let { cerrado ->
                    trasladoRepo?.sincronizarTraslado(cerrado, entidadesPeaje)
                }

                // Si el servidor rechazo la correccion (409) se guardo su version: el estado ya
                // no es FINALIZADO, y se avisa al tecnico antes de volver
                val estadoFinal = trasladoDao?.obtenerPorId(trasladoId)?.estado
                if (esCorreccion && estadoFinal != null && estadoFinal != "FINALIZADO") {
                    _uiState.update {
                        it.copy(
                            guardando = false,
                            avisoConflicto = "El jefe ya había resuelto este traslado (estado: $estadoFinal), " +
                                "por lo que tu corrección no se aplicó. Se muestra la decisión registrada en el servidor."
                        )
                    }
                    return@launch
                }

                _uiState.update { it.copy(guardando = false, trasladoCerradoExitoso = true) }
            } catch (e: Exception) {
                _uiState.update { it.copy(guardando = false, errorGeneral = e.message ?: "Error al cerrar traslado") }
            }
        }
    }
}
