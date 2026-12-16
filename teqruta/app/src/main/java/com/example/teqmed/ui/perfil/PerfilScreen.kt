package com.example.teqmed.ui.perfil

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.teqmed.ui.auth.AvisoFormulario
import com.example.teqmed.ui.auth.BotonConCarga
import com.example.teqmed.ui.auth.CampoFormulario

/** Mi perfil: el usuario con sesión iniciada modifica su nombre, correo y contraseña. */
@Composable
fun PerfilScreen(viewModel: PerfilViewModel) {
    val state by viewModel.uiState.collectAsState()

    Column(modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState())) {
        Card(
            modifier = Modifier.fillMaxWidth().animateContentSize(),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Mi perfil", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "RUT ${state.rut} · ${state.rol}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                CampoFormulario(state.nombre, viewModel::onNombreChange, "Nombre completo", Icons.Default.Person, state.nombreError)
                CampoFormulario(state.email, viewModel::onEmailChange, "Correo electrónico", Icons.Default.Email, state.emailError, teclado = KeyboardType.Email)

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text("Cambiar contraseña (opcional)", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                CampoFormulario(state.claveNueva, viewModel::onClaveNuevaChange, "Contraseña nueva", Icons.Default.Key, state.claveNuevaError, esClave = true)
                CampoFormulario(state.confirmacion, viewModel::onConfirmacionChange, "Repetir contraseña nueva", Icons.Default.Key, state.confirmacionError, esClave = true)

                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text("Para guardar, confirme con su contraseña actual", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                CampoFormulario(state.claveActual, viewModel::onClaveActualChange, "Contraseña actual", Icons.Default.Lock, state.claveActualError, esClave = true)

                AvisoFormulario(state.errorGeneral)
                AvisoFormulario(state.mensajeExito, esExito = true)
                Spacer(Modifier.height(12.dp))
                BotonConCarga("Guardar cambios", state.cargando, viewModel::guardar)
            }
        }
    }
}
