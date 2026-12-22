package mx.com.sierrasurenlinea.chofer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import mx.com.sierrasurenlinea.chofer.R
import androidx.compose.ui.unit.dp
import mx.com.sierrasurenlinea.chofer.datos.Telefono

@Composable
fun PantallaEntrar(ui: UiEstado, onEntrar: (String, String) -> Unit) {
    var telefono by rememberSaveable { mutableStateOf("") }
    var contrasena by rememberSaveable { mutableStateOf("") }
    var verContrasena by rememberSaveable { mutableStateOf(false) }
    val numeroValido = Telefono.normalizar(telefono) != null
    // Solo se avisa cuando ya escribió 10 o más dígitos y no cuadran (p. ej. 11 dígitos).
    val numeroMal = !numeroValido && telefono.count(Char::isDigit) >= 10
    val puede = numeroValido && contrasena.isNotBlank() && !ui.cargando

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .safeDrawingPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(32.dp))
            Text("Sierra Sur Chofer", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary)
            Text("Entra con tu número de celular y la contraseña que te dio la base de tu sitio.",
                style = MaterialTheme.typography.bodyLarge)

            OutlinedTextField(
                value = telefono, onValueChange = { telefono = Telefono.limpiarEntrada(it) },
                label = { Text("Número de celular") },
                placeholder = { Text("951 123 4567") },
                singleLine = true,
                isError = numeroMal,
                supportingText = { Text(if (numeroMal) "Revisa el número: deben ser 10 dígitos." else "10 dígitos, sin lada +52") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = contrasena, onValueChange = { contrasena = it },
                label = { Text("Contraseña") }, singleLine = true,
                visualTransformation = if (verContrasena) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { verContrasena = !verContrasena }) {
                        Icon(
                            painter = painterResource(if (verContrasena) R.drawable.ic_ojo_tachado else R.drawable.ic_ojo),
                            contentDescription = if (verContrasena) "Ocultar contraseña" else "Mostrar contraseña",
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (puede) onEntrar(telefono, contrasena) }),
                modifier = Modifier.fillMaxWidth(),
            )

            ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            Button(onClick = { onEntrar(telefono, contrasena) }, enabled = puede, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                if (ui.cargando) CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                else Text("Entrar", style = MaterialTheme.typography.titleMedium)
            }
            if (ui.cargando) {
                Text("La primera vez del día el servidor puede tardar hasta un minuto en responder.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
