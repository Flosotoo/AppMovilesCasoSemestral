package com.example.teqmed.data.repository

import com.example.teqmed.data.local.ParametroSistemaDao
import com.example.teqmed.data.local.ParametroSistemaEntity
import com.example.teqmed.data.remote.ClienteTarifaCne
import com.example.teqmed.domain.model.FuenteTarifa
import com.example.teqmed.domain.model.ResultadoTarifa

class TarifaCombustibleRepository(
    private val clienteCne: ClienteTarifaCne,
    private val parametroDao: ParametroSistemaDao
) {
    companion object {
        const val TIPO_PARAMETRO_CNE = "PRECIO_COMBUSTIBLE_LITRO_CNE"
        const val FUENTE_SERVIDOR = "Servidor TeqMed (referencia CNE, CLP/L)"
    }

    /**
     * Resuelve el precio por litro vigente, siempre en pesos chilenos (CLP/L),
     * aplicando arquitectura Offline-First de 2 niveles:
     * 1. Nivel 1 (Online): Consulta el precio registrado en ms-flota-destinos.
     *    Si responde exitosamente, actualiza SQLite Room sin duplicar registros.
     *    Si el Administrador configuró un ajuste manual (HU36), respeta el valor de Room.
     * 2. Nivel 2 (Fallback Room SQLite): Si no hay conexión o falla la red, lee de
     *    forma transparente el valor pre-sembrado o último registrado en Room.
     */
    suspend fun obtenerPrecioLitroVigente(): ResultadoTarifa {
        val cacheRoom = parametroDao.obtenerPorTipo(TIPO_PARAMETRO_CNE)

        // Respeto al ajuste manual del Administrador (HU36)
        if (cacheRoom != null && cacheRoom.fuenteReferencia.contains("Manual", ignoreCase = true)) {
            return ResultadoTarifa(
                precioLitro = cacheRoom.valor,
                fuente = FuenteTarifa.ROOM_CACHE,
                fechaActualizacion = cacheRoom.fechaActualizacion
            )
        }

        // Nivel 1: Consulta online del precio en CLP registrado en el servidor
        val onlineResult = runCatching { clienteCne.consultarPrecioOnline() }
        if (onlineResult.isSuccess) {
            val precio = onlineResult.getOrThrow()
            if (cacheRoom != null) {
                parametroDao.actualizar(
                    cacheRoom.copy(
                        valor = precio,
                        fuenteReferencia = FUENTE_SERVIDOR,
                        fechaActualizacion = System.currentTimeMillis()
                    )
                )
            } else {
                parametroDao.insertar(
                    ParametroSistemaEntity(
                        tipo = TIPO_PARAMETRO_CNE,
                        valor = precio,
                        fuenteReferencia = FUENTE_SERVIDOR,
                        fechaActualizacion = System.currentTimeMillis()
                    )
                )
            }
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

        return ResultadoTarifa(precioLitro = 1240.0, fuente = FuenteTarifa.ROOM_CACHE)
    }

    /**
     * Fuerza la sincronización explícita del precio en CLP con el servidor (HU19).
     */
    suspend fun sincronizarConCneOnline(): ResultadoTarifa {
        val precio = clienteCne.consultarPrecioOnline()
        val cacheRoom = parametroDao.obtenerPorTipo(TIPO_PARAMETRO_CNE)
        if (cacheRoom != null) {
            parametroDao.actualizar(
                cacheRoom.copy(
                    valor = precio,
                    fuenteReferencia = FUENTE_SERVIDOR,
                    fechaActualizacion = System.currentTimeMillis()
                )
            )
        } else {
            parametroDao.insertar(
                ParametroSistemaEntity(
                    tipo = TIPO_PARAMETRO_CNE,
                    valor = precio,
                    fuenteReferencia = FUENTE_SERVIDOR,
                    fechaActualizacion = System.currentTimeMillis()
                )
            )
        }
        return ResultadoTarifa(precioLitro = precio, fuente = FuenteTarifa.ONLINE)
    }
}
