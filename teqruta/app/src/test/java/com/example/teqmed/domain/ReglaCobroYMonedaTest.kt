package com.example.teqmed.domain

import com.example.teqmed.domain.calculo.CalculadoraCosto
import com.example.teqmed.domain.calculo.ConversorMoneda
import com.example.teqmed.domain.calculo.DestinoContable
import com.example.teqmed.domain.calculo.ReglaCobro
import com.example.teqmed.domain.calculo.SolicitudCalculo
import com.example.teqmed.domain.model.PropiedadVehiculo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReglaCobroYMonedaTest {

    private fun solicitud(propiedad: PropiedadVehiculo) = SolicitudCalculo(
        kilometrosDeclarados = 120.0, distanciaOficialKm = 120.0, propiedad = propiedad,
        rendimientoKmL = 12.0, montoPeaje = 2000, precioLitroVigente = 1300.0
    )

    @Test
    fun ambasReglasUsanLaMismaFormulaPeroDistintoDestinoContable() {
        val reglas: List<ReglaCobro> = listOf(ReglaCobro.CobroVehiculoEmpresa, ReglaCobro.CobroVehiculoParticular)
        // Se recorren como ReglaCobro: cada una responde con su propio comportamiento
        val costos = reglas.map { it.calcularCostoBase(solicitud(PropiedadVehiculo.EMPRESA)) }
        assertEquals(costos[0], costos[1], 0.001)
        assertEquals(13000.0, costos[0], 0.001) // 120 km / 12 km/L * 1300

        assertEquals(DestinoContable.GASTO_OPERATIVO, reglas[0].destinoContable)
        assertEquals(DestinoContable.REEMBOLSO_TECNICO, reglas[1].destinoContable)
        assertEquals(0.0, reglas[0].montoAReembolsar(13000.0), 0.001)
        assertEquals(13000.0, reglas[1].montoAReembolsar(13000.0), 0.001)
        assertTrue(reglas[0].lineaCombustible(1.0).concepto.contains("gasto operativo"))
        assertTrue(reglas[1].lineaCombustible(1.0).concepto.contains("Reembolso"))
    }

    @Test
    fun calculadora_aplicaLaReglaPolimorficaDelVehiculo() {
        val empresa = CalculadoraCosto.calcular(solicitud(PropiedadVehiculo.EMPRESA)).getOrThrow()
        val particular = CalculadoraCosto.calcular(solicitud(PropiedadVehiculo.PARTICULAR)).getOrThrow()

        assertEquals(empresa.costoTotal, particular.costoTotal, 0.001)
        assertEquals(0.0, empresa.reembolsoTecnico, 0.001)
        assertEquals(13000.0, particular.reembolsoTecnico, 0.001)
        assertEquals("Reembolso de combustible al tecnico", particular.desglose().first().concepto)
        assertEquals(15000.0, particular.desglose().last().monto, 0.001)
    }

    @Test
    fun conversorDeMoneda_usaElDolarDeLaApiExterna() {
        assertEquals(950.0, ConversorMoneda.dolarEnClp(mapOf("CLP" to 950.0, "EUR" to 0.9))!!, 0.001)
        assertNull(ConversorMoneda.dolarEnClp(mapOf("EUR" to 0.9)))
        assertNull(ConversorMoneda.dolarEnClp(mapOf("CLP" to 0.0)))
        assertEquals(100.0, ConversorMoneda.clpADolares(95000.0, 950.0), 0.001)
        assertEquals(0.0, ConversorMoneda.clpADolares(95000.0, 0.0), 0.001)
    }
}
