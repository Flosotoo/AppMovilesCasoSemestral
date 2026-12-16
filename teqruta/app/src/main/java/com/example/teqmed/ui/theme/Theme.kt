package com.example.teqmed.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val EsquemaClaro = lightColorScheme(
    primary = AzulTeqmed,
    onPrimary = Color.White,
    primaryContainer = AzulContenedor,
    onPrimaryContainer = AzulTeqmedOscuro,
    secondary = VerdeClinico,
    onSecondary = Color.White,
    secondaryContainer = VerdeContenedor,
    onSecondaryContainer = Color(0xFF0A3D2C),
    tertiary = NaranjoRuta,
    onTertiary = Color.White,
    background = FondoClaro,
    surface = Color.White,
    surfaceVariant = Color(0xFFE3ECF4)
)

private val EsquemaOscuro = darkColorScheme(
    primary = AzulTeqmedClaro,
    onPrimary = AzulTeqmedOscuro,
    primaryContainer = AzulTeqmedOscuro,
    onPrimaryContainer = AzulContenedor,
    secondary = VerdeClinicoClaro,
    onSecondary = Color(0xFF0A3D2C),
    secondaryContainer = Color(0xFF145C44),
    onSecondaryContainer = VerdeContenedor,
    tertiary = NaranjoRutaClaro,
    background = FondoOscuro,
    surface = SuperficieOscura,
    surfaceVariant = Color(0xFF22313E)
)

/**
 * Tema propio de TeqRuta. No usa el color dinamico de Android 12+ (que toma los colores
 * del fondo de pantalla) para que la app siempre se vea con los colores de TEQMED.
 */
@Composable
fun TEQMEDTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) EsquemaOscuro else EsquemaClaro,
        typography = Typography,
        content = content
    )
}
