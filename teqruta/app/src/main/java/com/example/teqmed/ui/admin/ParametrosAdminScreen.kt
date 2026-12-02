package com.example.teqmed.ui.admin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/**
 * Pantalla de Configuración de Tarifas CNE y Umbrales de Desviación (HU19, HU36, RF-16, RF-32).
 * Cero validaciones en composables: delega a ParametrosAdminViewModel y ValidadorParametro.
 */
@Composable
fun ParametrosAdminScreen(
    viewModel: ParametrosAdminViewModel
) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.consultarIndicadoresExternos()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Text(
                text = "Tarifas y Parámetros Operacionales",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Configuración de tarifas de combustible y tolerancias de auditoría",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Tarjeta Informativa de la Fuente Activa
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.size(10.dp))
                Column {
                    Text(
                        text = "Fuente activa del precio:",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = state.fuentePrecio.ifBlank { "Base de datos local" },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Formulario de Tarifas
        Card(
            modifier = Modifier.fillMaxWidth(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Valores de Cálculo",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                // Precios por litro en pesos chilenos, uno por combustible (referencia CNE)
                Text(
                    text = "Precios por litro (CLP/L), según referencia CNE (bencinaenlinea.cl)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CampoPrecioLitro("Gasolina 93", state.precioLitro, state.precioLitroError, viewModel::onPrecioLitroChange)
                CampoPrecioLitro("Gasolina 95", state.precioLitro95, state.precioLitro95Error, viewModel::onPrecioLitro95Change)
                CampoPrecioLitro("Gasolina 97", state.precioLitro97, state.precioLitro97Error, viewModel::onPrecioLitro97Change)
                CampoPrecioLitro("Diésel", state.precioLitroDiesel, state.precioLitroDieselError, viewModel::onPrecioLitroDieselChange)

                // Campo Umbral Porcentual
                OutlinedTextField(
                    value = state.umbralPct,
                    onValueChange = viewModel::onUmbralPctChange,
                    label = { Text("Umbral de Desviación Porcentual (%)") },
                    placeholder = { Text("10.0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = state.umbralPctError != null,
                    supportingText = {
                        state.umbralPctError?.let {
                            Text(text = it, color = MaterialTheme.colorScheme.error)
                        } ?: Text("Tolerancia porcentual admisible (1% a 100%)")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Campo Umbral en Km Absoluto
                OutlinedTextField(
                    value = state.umbralKm,
                    onValueChange = viewModel::onUmbralKmChange,
                    label = { Text("Umbral de Desviación Absoluta (km)") },
                    placeholder = { Text("5.0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = state.umbralKmError != null,
                    supportingText = {
                        state.umbralKmError?.let {
                            Text(text = it, color = MaterialTheme.colorScheme.error)
                        } ?: Text("Diferencia mínima en km para alertar desvío")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Mensaje de Éxito
        AnimatedVisibility(
            visible = state.mensajeExito != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            state.mensajeExito?.let { msg ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Mensaje de Error
        AnimatedVisibility(
            visible = state.errorGeneral != null,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            state.errorGeneral?.let { msg ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }
        }

        // Botones de Acción
        Button(
            onClick = viewModel::guardarParametros,
            enabled = !state.cargando,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            if (state.cargando) {
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp
                )
            } else {
                Icon(Icons.Default.Save, contentDescription = null)
                Spacer(modifier = Modifier.size(8.dp))
                Text("Guardar parámetros")
            }
        }

        OutlinedButton(
            onClick = viewModel::sincronizarConCneOnline,
            enabled = !state.cargando,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Icon(Icons.Default.CloudSync, contentDescription = null)
            Spacer(modifier = Modifier.size(8.dp))
            Text("Sincronizar precios con el servidor")
        }

        // Tarjeta de API Externa via Retrofit (open.er-api.com - IE 3.1.4: sin interferir con Room ni MS)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Tipos de Cambio en Línea (API Externa Retrofit)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = "Fuente: open.er-api.com · Solo informativo, no se usa en el cálculo de costos",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )

                state.indicadoresExternos?.let { ind ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("USD: $${"%,.1f".format(ind.dolarClp)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("EUR: $${"%,.1f".format(ind.euroClp)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("BRL: $${"%,.1f".format(ind.realClp)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                    if (ind.fechaActualizacion.isNotBlank()) {
                        Text(
                            text = "Actualizado: ${ind.fechaActualizacion}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }

                state.errorApiExterna?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                OutlinedButton(
                    onClick = viewModel::consultarIndicadoresExternos,
                    enabled = !state.cargandoApiExterna,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (state.cargandoApiExterna) "Consultando open.er-api.com..." else "Actualizar Tipos de Cambio")
                }
            }
        }
    }
}

/** Campo numerico de precio por litro (CLP/L) para un tipo de combustible. */
@Composable
private fun CampoPrecioLitro(
    combustible: String,
    valor: String,
    error: String?,
    onCambio: (String) -> Unit
) {
    OutlinedTextField(
        value = valor,
        onValueChange = onCambio,
        label = { Text("$combustible (CLP/L)") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        isError = error != null,
        supportingText = error?.let { { Text(text = it, color = MaterialTheme.colorScheme.error) } },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}
