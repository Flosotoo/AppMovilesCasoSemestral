package com.example.teqmed.domain.calculo

/**
 * Conversion de montos con el tipo de cambio de la API externa open.er-api.com.
 * La API entrega cuantas unidades de cada moneda vale 1 USD (rates["CLP"] = pesos por dolar).
 * El calculo del traslado sigue siendo en CLP: esto solo sirve para mostrar el equivalente.
 */
object ConversorMoneda {

    /** Pesos chilenos por dolar, o null si la respuesta no trae un valor valido. */
    fun dolarEnClp(tasas: Map<String, Double>): Double? =
        tasas["CLP"]?.takeIf { it > 0.0 }

    /** Monto en CLP convertido a USD. Con un dolar no valido devuelve 0. */
    fun clpADolares(montoClp: Double, dolarClp: Double): Double =
        if (dolarClp <= 0.0) 0.0 else montoClp / dolarClp
}
