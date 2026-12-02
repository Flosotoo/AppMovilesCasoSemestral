package com.example.teqmed.ui.trip

import com.example.teqmed.domain.calculo.DetectorDesviacion
import com.example.teqmed.domain.model.Desviacion
import com.example.teqmed.domain.model.ItemPeaje
import com.example.teqmed.domain.model.SentidoTraslado
import com.example.teqmed.domain.validator.ValidadorTraslado
import java.util.Locale

/**
 * Estado inmutable de la pantalla de Cierre de Traslado (Check-out).
 * Prohibición estricta: ninguna validación se ejecuta en Composables.
 */
data class CierreTrasladoUiState(
    val odometroInicial: Double = 0.0,
    val odometroFinal: String = "",
    val odometroFinalError: String? = null,
    val sentido: SentidoTraslado = SentidoTraslado.IDA,
    val distanciaOficialKm: Double = 0.0,
    // Tolerancias configuradas por el administrador (Tarifas); se cargan al abrir la pantalla
    val umbralPct: Double = Desviacion.UMBRAL_PCT_DEFECTO,
    val umbralKm: Double = Desviacion.UMBRAL_KM_ABSOLUTO,

    // Feedback de desvío en tiempo real (HU20 -> RF-11)
    val alertaDesvio: String? = null,
    val desvioSuperaUmbral: Boolean = false,

    // Lista dinámica de peajes (0 a N peajes por viaje)
    val peajes: List<ItemPeaje> = emptyList(),

    // Geolocalización discreta de presencia (Check-out)
    val latitudGpsFin: Double? = null,
    val longitudGpsFin: Double? = null,
    val capturandoGps: Boolean = false,

    // Correccion de un traslado OBSERVADO por el jefe (se reabre con sus datos)
    val esCorreccion: Boolean = false,
    val comentarioObservacion: String? = null,

    // Control de UI
    val guardando: Boolean = false,
    val errorGeneral: String? = null,
    val trasladoCerradoExitoso: Boolean = false,
    /** La correccion no se aplico porque el jefe ya habia resuelto el traslado en el servidor. */
    val avisoConflicto: String? = null
) {
    val totalPeajes: Int
        get() = peajes.sumOf { it.montoNumerico }

    val tienePeajes: Boolean
        get() = peajes.isNotEmpty()

    /**
     * Valida el formulario completo (odómetro y cada peaje de la lista dinámica).
     */
    fun validar(): CierreTrasladoUiState {
        val resOdo = ValidadorTraslado.validarOdometroFinal(odometroFinal, odometroInicial)
        val peajesValidados = ValidadorTraslado.validarListaPeajes(peajes)

        var alerta: String? = null
        var supera = false

        val odoNum = odometroFinal.toDoubleOrNull()
        if (resOdo.esValido && odoNum != null && odoNum > odometroInicial && distanciaOficialKm > 0) {
            val distDeclarada = odoNum - odometroInicial
            // Mismos umbrales que usa el calculo al guardar, para que la alerta no contradiga el resultado
            val desv = DetectorDesviacion.evaluar(
                declarada = distDeclarada,
                oficial = distanciaOficialKm,
                umbralPorcentaje = umbralPct,
                umbralKmAbsoluto = umbralKm
            )
            // %+.1f pone el signo correcto: +12.3 o -5.0
            val pctStr = String.format(Locale.US, "%+.1f", desv.porcentajeConSigno)
            val tolerancia = String.format(Locale.US, "%.0f%% o %.0f km", umbralPct, umbralKm)
            if (desv.superaUmbral) {
                alerta = "Alerta de Desvío ($pctStr%) - El kilometraje declarado supera la tolerancia permitida ($tolerancia). Pasará a revisión de jefatura"
                supera = true
            } else {
                alerta = "Kilometraje dentro del rango esperado ($pctStr%)"
                supera = false
            }
        }

        return copy(
            odometroFinalError = resOdo.mensajeError,
            alertaDesvio = alerta,
            desvioSuperaUmbral = supera,
            peajes = peajesValidados
        )
    }

    val formularioValido: Boolean
        get() = odometroFinalError == null &&
                odometroFinal.isNotBlank() &&
                peajes.all { it.esValido }
}
