package com.example.teqmed.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

/** Recuperación de contraseña con RUT + correo de la cuenta. */
@Composable
fun RecuperarClaveScreen(viewModel: RecuperarClaveViewModel, onVolver: () -> Unit) {
    val state by viewModel.uiState.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(24.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        LogoTeqRuta()
        Spacer(Modifier.height(16.dp))
        Card(modifier = Modifier.fillMaxWidth(), elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Recuperar contraseña", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "Ingrese el RUT y el correo de su cuenta y elija una contraseña nueva.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                CampoFormulario(state.rut, viewModel::onRutChange, "RUT (12345678-9)", Icons.Default.Badge, state.rutError, habilitado = !state.claveCambiada)
                CampoFormulario(state.email, viewModel::onEmailChange, "Correo electrónico", Icons.Default.Email, state.emailError, teclado = KeyboardType.Email, habilitado = !state.claveCambiada)
                CampoFormulario(state.claveNueva, viewModel::onClaveNuevaChange, "Contraseña nueva", Icons.Default.Lock, state.claveNuevaError, esClave = true, habilitado = !state.claveCambiada)
                CampoFormulario(state.confirmacion, viewModel::onConfirmacionChange, "Repetir contraseña nueva", Icons.Default.Lock, state.confirmacionError, esClave = true, habilitado = !state.claveCambiada)
                AvisoFormulario(state.errorGeneral)
                AvisoFormulario(if (state.claveCambiada) "Contraseña actualizada. Ya puede iniciar sesión." else null, esExito = true)
                Spacer(Modifier.height(12.dp))
                if (state.claveCambiada) {
                    BotonConCarga("Ir a iniciar sesión", cargando = false, onClick = onVolver)
                } else {
                    BotonConCarga("Cambiar contraseña", state.cargando, viewModel::recuperar)
                }
            }
        }
        TextButton(onClick = onVolver) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            Text("  Volver al inicio de sesión")
        }
    }
}
