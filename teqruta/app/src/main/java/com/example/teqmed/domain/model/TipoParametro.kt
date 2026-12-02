package com.example.teqmed.domain.model

enum class TipoParametro {
    /** Precio de la gasolina 93 en CLP/L (clave original, se mantuvo para no romper datos existentes). */
    PRECIO_COMBUSTIBLE_LITRO_CNE,
    PRECIO_LITRO_GASOLINA_95,
    PRECIO_LITRO_GASOLINA_97,
    PRECIO_LITRO_DIESEL,
    UMBRAL_DESVIACION_PORCENTAJE,
    UMBRAL_DESVIACION_KM_ABSOLUTO;

    companion object {
        /** Parametro de precio (CLP/L) que corresponde a cada combustible. */
        fun precioPara(combustible: TipoCombustible): TipoParametro = when (combustible) {
            TipoCombustible.GASOLINA_93 -> PRECIO_COMBUSTIBLE_LITRO_CNE
            TipoCombustible.GASOLINA_95 -> PRECIO_LITRO_GASOLINA_95
            TipoCombustible.GASOLINA_97 -> PRECIO_LITRO_GASOLINA_97
            TipoCombustible.DIESEL -> PRECIO_LITRO_DIESEL
        }

        /** Igual que [precioPara] pero desde el texto guardado en Room; si no se reconoce usa gasolina 93. */
        fun precioPara(combustible: String?): TipoParametro {
            val tipo = TipoCombustible.entries.firstOrNull { it.name == combustible } ?: TipoCombustible.GASOLINA_93
            return precioPara(tipo)
        }
    }
}
