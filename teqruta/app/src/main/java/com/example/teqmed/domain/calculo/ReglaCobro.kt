package com.example.teqmed.domain.calculo

import com.example.teqmed.domain.model.LineaCosto
import com.example.teqmed.domain.model.PropiedadVehiculo

/** A quien se imputa el costo del combustible de un traslado. */
enum class DestinoContable { GASTO_OPERATIVO, REEMBOLSO_TECNICO }

/**
 * Regla de cobro segun regimen de propiedad del vehiculo (RN02).
 *
 * Patron "metodo plantilla": la formula del combustible es la misma para todos
 *     C = (D / R) * P_litro
 * y vive una sola vez en la clase base (calcularCostoBase). Lo que cambia segun el
 * vehiculo es a quien se le paga ese monto, y eso lo define cada subclase:
 *  - Empresa: es gasto operativo de TEQMED; no se le debe nada al tecnico.
 *  - Particular: el tecnico pago con su auto y su bencina, asi que se le reembolsa.
 *
 * CalculadoraCosto trabaja con el tipo ReglaCobro sin saber cual es (polimorfismo):
 * pide la regla con para(propiedad) y llama a los metodos sobrescritos.
 */
sealed class ReglaCobro {

    abstract val descripcion: String
    abstract val destinoContable: DestinoContable

    /** Cuanto hay que devolverle al tecnico de ese costo de combustible. */
    abstract fun montoAReembolsar(costoCombustible: Double): Double

    /** Linea del desglose con el nombre contable que corresponde al regimen. */
    abstract fun lineaCombustible(costoCombustible: Double): LineaCosto

    /** Formula comun (RN02). Las subclases no la repiten. */
    fun calcularCostoBase(s: SolicitudCalculo): Double =
        litrosConsumidos(s.kilometrosDeclarados, s.rendimientoKmL) * s.precioLitroVigente

    fun litrosConsumidos(km: Double, rendimientoKmL: Double): Double =
        if (rendimientoKmL <= 0) 0.0 else km / rendimientoKmL

    /** Vehiculo de la empresa. Costeo de combustible operativo TEQMED SpA. */
    object CobroVehiculoEmpresa : ReglaCobro() {
        override val descripcion = "Combustible operativo empresa (CNE)"
        override val destinoContable = DestinoContable.GASTO_OPERATIVO

        override fun montoAReembolsar(costoCombustible: Double): Double = 0.0

        override fun lineaCombustible(costoCombustible: Double): LineaCosto =
            LineaCosto("Combustible flota TEQMED (gasto operativo)", costoCombustible)
    }

    /** Vehiculo particular. Reembolso directo de combustible al tecnico (CNE). */
    object CobroVehiculoParticular : ReglaCobro() {
        override val descripcion = "Reembolso combustible tecnico (CNE)"
        override val destinoContable = DestinoContable.REEMBOLSO_TECNICO

        override fun montoAReembolsar(costoCombustible: Double): Double = costoCombustible

        override fun lineaCombustible(costoCombustible: Double): LineaCosto =
            LineaCosto("Reembolso de combustible al tecnico", costoCombustible)
    }

    companion object {
        fun para(propiedad: PropiedadVehiculo): ReglaCobro = when (propiedad) {
            PropiedadVehiculo.EMPRESA -> CobroVehiculoEmpresa
            PropiedadVehiculo.PARTICULAR -> CobroVehiculoParticular
        }
    }
}
