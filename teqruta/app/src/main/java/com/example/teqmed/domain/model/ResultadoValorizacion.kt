package com.example.teqmed.domain.model

/**
 * Salida de CalculadoraCosto (RF-15).
 * Conserva el precio y la tarifa usados para garantizar la
 * inmutabilidad historica exigida por RF-17.
 */
data class LineaCosto(val concepto: String, val monto: Double)

data class ResultadoValorizacion(
    val kilometrosComputados: Double,
    val costoCombustibleOReembolso: Double,
    val montoPeaje: Int,
    val costoTotal: Double,
    val precioLitroAplicado: Double,
    val tarifaKmAplicada: Double,
    val reglaAplicada: String,
    val desviacion: Desviacion,
    /** Linea del combustible con el nombre que le da la regla de cobro (empresa o particular). */
    val lineaCombustible: LineaCosto = LineaCosto(reglaAplicada, costoCombustibleOReembolso),
    /** Lo que se le devuelve al tecnico: solo existe si uso su vehiculo particular. */
    val reembolsoTecnico: Double = 0.0
) {
    fun desglose(): List<LineaCosto> = listOf(
        lineaCombustible,
        LineaCosto("Peajes", montoPeaje.toDouble()),
        LineaCosto("Total", costoTotal)
    )
}