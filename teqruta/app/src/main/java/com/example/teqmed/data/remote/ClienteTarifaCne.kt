package com.example.teqmed.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

interface ClienteTarifaCne {
    /**
     * Consulta en linea el precio de un combustible en pesos chilenos por litro (CLP/L).
     * @param tipoParametro clave del precio, por ejemplo PRECIO_LITRO_DIESEL.
     * Lanza IOException si no hay conexion de red o timeout.
     */
    suspend fun consultarPrecioOnline(tipoParametro: String): Double
}

/**
 * Obtiene el precio por litro en pesos chilenos desde ms-flota-destinos (:8082).
 *
 * La oficina registra un precio por tipo de combustible (gasolina 93, 95, 97 y diesel)
 * tomando la referencia oficial de la CNE (bencinaenlinea.cl), asi todos los equipos usan
 * el mismo precio en CLP. El precio ya NO se estima a partir del dolar: el tipo de cambio
 * de open.er-api.com solo se muestra como indicador informativo.
 */
class ClienteTarifaServidor(
    private val api: MaestrosApiService = RetrofitClient.maestrosApi
) : ClienteTarifaCne {

    override suspend fun consultarPrecioOnline(tipoParametro: String): Double = withContext(Dispatchers.IO) {
        val parametros = try {
            api.listarParametros()
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException("Fallo al consultar el precio en ms-flota-destinos: ${e.message}", e)
        }

        val precioClp = parametros.firstOrNull { it.tipo == tipoParametro }?.valor
            ?: throw IOException("El servidor no tiene registrado el precio $tipoParametro")

        if (precioClp <= 0.0) {
            throw IOException("Precio de combustible inválido recibido del servidor")
        }
        precioClp
    }
}
