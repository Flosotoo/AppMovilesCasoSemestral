package com.example.teqmed.domain.calculo

import com.example.teqmed.domain.error.ErrorDominio
import com.example.teqmed.domain.error.fallar
import com.example.teqmed.domain.model.ResultadoValorizacion

/**
 * Motor de valorizacion unificado (EP03, RN02).
 * Formula unica de combustible para todos los vehiculos:
 *     C = (D / R) * P_litro + peajes
 * P_litro es el precio en CLP/L del combustible del vehiculo (gasolina 93, 95, 97 o diesel).
 */
object CalculadoraCosto {

    fun calcular(s: SolicitudCalculo): Result<ResultadoValorizacion> {

        if (s.rendimientoKmL <= 0) {
            return fallar(ErrorDominio.Negocio.RendimientoInvalido("sin patente"))
        }
        if (s.distanciaOficialKm <= 0) {
            return fallar(ErrorDominio.Negocio.DistanciaOficialNoDefinida("seleccionado"))
        }
        if (s.precioLitroVigente <= 0) {
            return fallar(ErrorDominio.Negocio.TarifasNoVigentes)
        }
        if (!s.esValida()) {
            return fallar(ErrorDominio.Negocio.DatosIncompletos("kilometraje o peaje"))
        }

        val regla = ReglaCobro.para(s.propiedad)
        val costoBase = regla.calcularCostoBase(s)
        val total = costoBase + s.montoPeaje

        if (total <= 0.0) {
            return fallar(ErrorDominio.Negocio.CostoInvalido(total))
        }

        val desviacion = DetectorDesviacion.evaluar(
            declarada = s.kilometrosDeclarados,
            oficial = s.distanciaOficialKm,
            umbralPorcentaje = s.umbralDesviacionPct,
            umbralKmAbsoluto = s.umbralDesviacionKmAbsoluto
        )

        return Result.success(
            ResultadoValorizacion(
                kilometrosComputados = s.kilometrosDeclarados,
                costoCombustibleOReembolso = costoBase,
                montoPeaje = s.montoPeaje,
                costoTotal = total,
                precioLitroAplicado = s.precioLitroVigente,   // congelado CNE - RF-17
                // Costo de combustible por km recorrido (CLP/km) = precio por litro / rendimiento.
                // Queda congelado junto al precio para auditar el calculo despues.
                tarifaKmAplicada = s.precioLitroVigente / s.rendimientoKmL,
                reglaAplicada = regla.descripcion,
                desviacion = desviacion,
                // Polimorfismo: cada regla decide como se llama la linea y cuanto se reembolsa
                lineaCombustible = regla.lineaCombustible(costoBase),
                reembolsoTecnico = regla.montoAReembolsar(costoBase)
            )
        )
    }
}
