package com.example.teqmed.domain

import com.example.teqmed.domain.calculo.CalculadoraCosto
import com.example.teqmed.domain.calculo.DetectorDesviacion
import com.example.teqmed.domain.calculo.ReglaCobro
import com.example.teqmed.domain.calculo.SolicitudCalculo
import com.example.teqmed.domain.model.DecisionValidacion
import com.example.teqmed.domain.model.PropiedadVehiculo
import com.example.teqmed.domain.validator.ValidadorDestino
import com.example.teqmed.domain.validator.ValidadorLogin
import com.example.teqmed.domain.validator.ValidadorPeriodoReporte
import com.example.teqmed.domain.validator.ValidadorResolucion
import com.example.teqmed.domain.validator.ValidadorTraslado
import com.example.teqmed.domain.validator.ValidadorUsuario
import com.example.teqmed.domain.validator.ValidadorVehiculo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DominioCompletoTest {

    @Test
    fun calculadoraCosto_calculaEmpresaYParticularConFormulaUnificadaCne() {
        val solEmpresa = SolicitudCalculo(
            kilometrosDeclarados = 120.0,
            distanciaOficialKm = 100.0,
            propiedad = PropiedadVehiculo.EMPRESA,
            rendimientoKmL = 12.0,
            montoPeaje = 3000,
            precioLitroVigente = 1200.0
        )
        val resEmpresa = CalculadoraCosto.calcular(solEmpresa).getOrThrow()
        assertEquals(12000.0, resEmpresa.costoCombustibleOReembolso, 0.01)
        assertEquals(15000.0, resEmpresa.costoTotal, 0.01)
        assertTrue(resEmpresa.desviacion.superaUmbral)

        val solParticular = solEmpresa.copy(propiedad = PropiedadVehiculo.PARTICULAR, kilometrosDeclarados = 100.0, montoPeaje = 0)
        val resParticular = CalculadoraCosto.calcular(solParticular).getOrThrow()
        assertEquals(10000.0, resParticular.costoTotal, 0.01)
        assertFalse(resParticular.desviacion.superaUmbral)
        assertEquals(0.0, ReglaCobro.para(PropiedadVehiculo.EMPRESA).litrosConsumidos(10.0, 0.0), 0.01)
    }

    @Test
    fun calculadoraCosto_rechazaEntradasInvalidas() {
        val base = SolicitudCalculo(10.0, 10.0, PropiedadVehiculo.EMPRESA, 12.0, 0, 1240.0)
        assertTrue(CalculadoraCosto.calcular(base.copy(rendimientoKmL = 0.0)).isFailure)
        assertTrue(CalculadoraCosto.calcular(base.copy(distanciaOficialKm = 0.0)).isFailure)
        assertTrue(CalculadoraCosto.calcular(base.copy(precioLitroVigente = 0.0)).isFailure)
        assertTrue(CalculadoraCosto.calcular(base.copy(kilometrosDeclarados = -5.0)).isFailure)
        assertTrue(CalculadoraCosto.calcular(base.copy(montoPeaje = -100)).isFailure)

        val desvDefecto = DetectorDesviacion.evaluar(declarada = 50.0, oficial = 100.0)
        assertTrue(desvDefecto.superaUmbral)
        assertEquals(-50.0, desvDefecto.porcentajeConSigno, 0.01)
    }

    @Test
    fun validadoresDeLoginUsuarioVehiculoDestinoPeriodoResolucionYTraslado() {
        // Login
        assertFalse(ValidadorLogin.validarEmail("").esExitoso)
        assertFalse(ValidadorLogin.validarEmail("sin-arroba").esExitoso)
        assertTrue(ValidadorLogin.validarEmail("admin@teqmed.cl").esExitoso)
        assertFalse(ValidadorLogin.validarClave("").esExitoso)
        assertFalse(ValidadorLogin.validarClave("123").esExitoso)
        assertTrue(ValidadorLogin.validarClave("admin123").esExitoso)

        // Usuario
        assertFalse(ValidadorUsuario.validarRut("").esExitoso)
        assertFalse(ValidadorUsuario.validarRut("123").esExitoso)
        assertTrue(ValidadorUsuario.validarRut("12345678-9").esExitoso)
        assertFalse(ValidadorUsuario.validarNombre("A").esExitoso)
        assertTrue(ValidadorUsuario.validarNombre("Juan Perez").esExitoso)
        assertFalse(ValidadorUsuario.validarEmail("malo").esExitoso)
        assertTrue(ValidadorUsuario.validarEmail("juan@teqmed.cl").esExitoso)
        assertFalse(ValidadorUsuario.validarRol(null).esExitoso)
        assertTrue(ValidadorUsuario.validarRol(1L).esExitoso)

        // Vehiculo
        assertFalse(ValidadorVehiculo.validarPatente("").esExitoso)
        assertFalse(ValidadorVehiculo.validarPatente("AB1").esExitoso)
        assertTrue(ValidadorVehiculo.validarPatente("KJTR45").esExitoso)
        assertFalse(ValidadorVehiculo.validarTexto("", "Marca").esExitoso)
        assertTrue(ValidadorVehiculo.validarTexto("Toyota", "Marca").esExitoso)
        assertFalse(ValidadorVehiculo.validarRendimiento("").esExitoso)
        assertFalse(ValidadorVehiculo.validarRendimiento("abc").esExitoso)
        assertFalse(ValidadorVehiculo.validarRendimiento("0").esExitoso)
        assertFalse(ValidadorVehiculo.validarRendimiento("60").esExitoso)
        assertTrue(ValidadorVehiculo.validarRendimiento("12.5").esExitoso)

        // Destino
        assertFalse(ValidadorDestino.validarTexto("", "Comuna").esExitoso)
        assertTrue(ValidadorDestino.validarTexto("Concepción", "Comuna").esExitoso)
        assertFalse(ValidadorDestino.validarDistanciaOficial("").esExitoso)
        assertFalse(ValidadorDestino.validarDistanciaOficial("0").esExitoso)
        assertTrue(ValidadorDestino.validarDistanciaOficial("98.0").esExitoso)

        // Periodo y Resolucion
        assertFalse(ValidadorPeriodoReporte.validarRango(2000L, 1000L).esExitoso)
        assertTrue(ValidadorPeriodoReporte.validarRango(1000L, 2000L).esExitoso)
        assertTrue(ValidadorResolucion.validarComentario(DecisionValidacion.VALIDADO, "").esExitoso)
        assertFalse(ValidadorResolucion.validarComentario(DecisionValidacion.OBSERVADO, "").esExitoso)
        assertTrue(ValidadorResolucion.validarComentario(DecisionValidacion.RECHAZADO, "Distancia inconsistente").esExitoso)

        // Traslado
        assertFalse(ValidadorTraslado.validarSeleccionDestino(null).esExitoso)
        assertTrue(ValidadorTraslado.validarSeleccionDestino(1L).esExitoso)
        assertFalse(ValidadorTraslado.validarSeleccionVehiculo(null).esExitoso)
        assertTrue(ValidadorTraslado.validarSeleccionVehiculo("KJTR45").esExitoso)
        assertFalse(ValidadorTraslado.validarOdometroInicial("-1").esExitoso)
        assertTrue(ValidadorTraslado.validarOdometroInicial("1000").esExitoso)
        assertFalse(ValidadorTraslado.validarOdometroFinal("900", 1000.0).esExitoso)
        assertTrue(ValidadorTraslado.validarOdometroFinal("1100", 1000.0).esExitoso)
        assertTrue(ValidadorTraslado.validarMontoPeaje("").esExitoso)
        assertFalse(ValidadorTraslado.validarMontoPeaje("-5").esExitoso)
        assertFalse(ValidadorTraslado.validarEvidenciaPeaje("2500", null).esExitoso)
        assertTrue(ValidadorTraslado.validarEvidenciaPeaje("2500", "file://foto.jpg").esExitoso)
    }
}
