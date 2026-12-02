package com.example.teqmed.data.repository

import com.example.teqmed.data.local.ParametroSistemaDao
import com.example.teqmed.data.local.ParametroSistemaEntity
import com.example.teqmed.data.remote.ClienteTarifaCne
import com.example.teqmed.domain.model.FuenteTarifa
import com.example.teqmed.domain.model.ResultadoTarifa
import com.example.teqmed.domain.model.TipoParametro

class TarifaCombustibleRepository(
    private val clienteCne: ClienteTarifaCne,
    private val parametroDao: ParametroSistemaDao
) {
    companion object {
        /** Precio de la gasolina 93 (clave original). */
        const val TIPO_PARAMETRO_CNE = "PRECIO_COMBUSTIBLE_LITRO_CNE"
        const val FUENTE_SERVIDOR = "Servidor TeqMed (referencia CNE, CLP/L)"

        /** Los cuatro precios por litro, uno por tipo de combustible. */
        val PARAMETROS_PRECIO = listOf(
            TipoParametro.PRECIO_COMBUSTIBLE_LITRO_CNE.name,
            TipoParametro.PRECIO_LITRO_GASOLINA_95.name,
            TipoParametro.PRECIO_LITRO_GASOLINA_97.name,
            TipoParametro.PRECIO_LITRO_DIESEL.name
        )
    }

    /**
     * Resuelve el precio por litro vigente de un combustible, siempre en pesos chilenos (CLP/L),
     * aplicando arquitectura Offline-First de 2 niveles:
     * 1. Nivel 1 (Online): Consulta el precio registrado en ms-flota-destinos.
     *    Si responde exitosamente, actualiza SQLite Room sin duplicar registros.
     *    Si el Administrador cambio el precio sin conexion (pendiente de envio), respeta Room.
     * 2. Nivel 2 (Fallback Room SQLite): Si no hay conexión o falla la red, lee de
     *    forma transparente el valor pre-sembrado o último registrado en Room.
     *
     * Devuelve null si no hay precio en ningún lado: no se inventa un valor en código.
     *
     * @param tipoParametro clave del precio del combustible (ver [TipoParametro.precioPara]).
     */
    suspend fun obtenerPrecioLitroVigente(tipoParametro: String = TIPO_PARAMETRO_CNE): ResultadoTarifa? {
        val cacheRoom = parametroDao.obtenerPorTipo(tipoParametro)

        // Ajuste del Administrador guardado sin conexion y aun no enviado (HU36): manda el telefono.
        // Ya enviado, el servidor tiene ese mismo valor y se consulta normalmente.
        if (cacheRoom != null && cacheRoom.valor > 0 && cacheRoom.pendienteSync) {
            return ResultadoTarifa(
                precioLitro = cacheRoom.valor,
                fuente = FuenteTarifa.ROOM_CACHE,
                fechaActualizacion = cacheRoom.fechaActualizacion
            )
        }

        // Nivel 1: Consulta online del precio en CLP registrado en el servidor
        val onlineResult = runCatching { clienteCne.consultarPrecioOnline(tipoParametro) }
        if (onlineResult.isSuccess) {
            val precio = onlineResult.getOrThrow()
            guardarEnRoom(tipoParametro, precio, cacheRoom)
            return ResultadoTarifa(precioLitro = precio, fuente = FuenteTarifa.ONLINE)
        }

        // Nivel 2: Fallback Room SQLite local (pre-sembrado en DatosIniciales)
        if (cacheRoom != null && cacheRoom.valor > 0) {
            return ResultadoTarifa(
                precioLitro = cacheRoom.valor,
                fuente = FuenteTarifa.ROOM_CACHE,
                fechaActualizacion = cacheRoom.fechaActualizacion
            )
        }

        // Sin servidor y sin dato local: el ViewModel informa "Tarifa de combustible no disponible"
        return null
    }

    /**
     * Fuerza la sincronización explícita de los cuatro precios en CLP con el servidor (HU19).
     * Devuelve el de gasolina 93 para el mensaje de la pantalla. Lanza IOException sin conexión.
     */
    suspend fun sincronizarConCneOnline(): ResultadoTarifa {
        var precio93 = 0.0
        for (tipo in PARAMETROS_PRECIO) {
            val precio = clienteCne.consultarPrecioOnline(tipo)
            guardarEnRoom(tipo, precio, parametroDao.obtenerPorTipo(tipo))
            if (tipo == TIPO_PARAMETRO_CNE) precio93 = precio
        }
        return ResultadoTarifa(precioLitro = precio93, fuente = FuenteTarifa.ONLINE)
    }

    private suspend fun guardarEnRoom(tipo: String, precio: Double, cacheRoom: ParametroSistemaEntity?) {
        if (cacheRoom != null) {
            parametroDao.actualizar(
                cacheRoom.copy(
                    valor = precio,
                    fuenteReferencia = FUENTE_SERVIDOR,
                    fechaActualizacion = System.currentTimeMillis(),
                    pendienteSync = false
                )
            )
        } else {
            parametroDao.insertar(
                ParametroSistemaEntity(
                    tipo = tipo,
                    valor = precio,
                    fuenteReferencia = FUENTE_SERVIDOR,
                    fechaActualizacion = System.currentTimeMillis()
                )
            )
        }
    }
}
