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
import androidx.compose.material.icons.filled.Person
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

/** Registro de usuario (la cuenta queda pendiente hasta que un administrador la active). */
@Composable
fun RegistroScreen(viewModel: RegistroViewModel, onVolver: () -> Unit) {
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
                Text("Crear cuenta", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    "La cuenta se crea como Técnico y un administrador debe activarla.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                CampoFormulario(state.rut, viewModel::onRutChange, "RUT (12345678-9)", Icons.Default.Badge, state.rutError, habilitado = !state.registrado)
                CampoFormulario(state.nombre, viewModel::onNombreChange, "Nombre completo", Icons.Default.Person, state.nombreError, habilitado = !state.registrado)
                CampoFormulario(state.email, viewModel::onEmailChange, "Correo electrónico", Icons.Default.Email, state.emailError, teclado = KeyboardType.Email, habilitado = !state.registrado)
                CampoFormulario(state.clave, viewModel::onClaveChange, "Contraseña", Icons.Default.Lock, state.claveError, esClave = true, habilitado = !state.registrado)
                CampoFormulario(state.confirmacion, viewModel::onConfirmacionChange, "Repetir contraseña", Icons.Default.Lock, state.confirmacionError, esClave = true, habilitado = !state.registrado)
                AvisoFormulario(state.errorGeneral)
                AvisoFormulario(
                    if (state.registrado) "Cuenta creada. Podrá ingresar cuando un administrador la active." else null,
                    esExito = true
                )
                Spacer(Modifier.height(12.dp))
                if (state.registrado) {
                    BotonConCarga("Volver al inicio de sesión", cargando = false, onClick = onVolver)
                } else {
                    BotonConCarga("Registrarme", state.cargando, viewModel::registrar)
                }
            }
        }
        TextButton(onClick = onVolver) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
            Text("  Volver al inicio de sesión")
        }
    }
}
