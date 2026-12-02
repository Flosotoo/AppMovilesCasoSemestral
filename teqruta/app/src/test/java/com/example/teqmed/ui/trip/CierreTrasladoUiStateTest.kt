package com.example.teqmed.ui.trip

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CierreTrasladoUiStateTest {

    @Test
    fun alertaDeDesvio_usaLosUmbralesConfigurados() {
        // 20 km oficiales, 24 declarados = +20%
        val base = CierreTrasladoUiState(odometroInicial = 1000.0, odometroFinal = "1024", distanciaOficialKm = 20.0)

        // Con los valores por defecto (10% / 5 km) supera la tolerancia
        assertTrue(base.validar().desvioSuperaUmbral)

        // Si el administrador configuro 25% y 10 km, la pantalla no debe alertar
        val tolerante = base.copy(umbralPct = 25.0, umbralKm = 10.0).validar()
        assertFalse(tolerante.desvioSuperaUmbral)
        assertTrue(tolerante.alertaDesvio!!.contains("+20.0%"))
    }

    @Test
    fun desvioNegativo_seMuestraConUnSoloSigno() {
        // 20 km oficiales, 17 declarados = -15%
        val estado = CierreTrasladoUiState(odometroInicial = 1000.0, odometroFinal = "1017", distanciaOficialKm = 20.0).validar()

        assertTrue(estado.alertaDesvio!!.contains("-15.0%"))
        assertFalse(estado.alertaDesvio!!.contains("+-"))
    }
}
