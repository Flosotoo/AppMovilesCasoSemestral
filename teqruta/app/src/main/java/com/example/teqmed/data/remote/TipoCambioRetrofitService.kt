package com.example.teqmed.data.remote

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET

data class ExchangeRateResponseDto(
    @SerializedName("result") val result: String? = null,
    @SerializedName("time_last_update_utc") val timeLastUpdateUtc: String? = null,
    @SerializedName("rates") val rates: Map<String, Double>? = null
)

/**
 * Servicio Retrofit para consumo de API externa publica de tipo de cambio
 * (ExchangeRate-API: https://open.er-api.com/v6/latest/USD - IE 3.1.4, RF-16).
 * Opera de forma independiente sin interferir con Room ni los microservicios propios.
 */
interface TipoCambioRetrofitService {
    @GET("v6/latest/USD")
    suspend fun consultarTiposDeCambio(): ExchangeRateResponseDto
}
