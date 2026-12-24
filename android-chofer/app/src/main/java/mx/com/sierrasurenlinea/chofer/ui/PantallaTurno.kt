package mx.com.sierrasurenlinea.chofer.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import mx.com.sierrasurenlinea.chofer.datos.MiTurno
import mx.com.sierrasurenlinea.chofer.datos.Turno
import mx.com.sierrasurenlinea.chofer.ubicacion.ServicioUbicacion

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PantallaTurno(ui: UiEstado, vm: ChoferViewModel) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(ui.turno?.sitio ?: "Mi turno") },
                actions = {
                    TextButton(onClick = vm::refrescar, enabled = !ui.cargando) { Text("Actualizar") }
                    TextButton(onClick = vm::salir) { Text("Salir") }
                },
            )
        },
    ) { relleno ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(relleno)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (ui.cargando) LinearProgressIndicator(Modifier.fillMaxWidth())
            ui.error?.let { TarjetaError(it, vm::limpiarError) }

            val turno = ui.turno
            if (turno == null) {
                Text("Cargando tu turno…")
            } else {
                TarjetaTurno(ui.nombre, turno)
                TarjetaViajes()
                TarjetaUbicacion(ui, turno, vm)
                Acciones(turno, ui.cargando, vm::accion)
            }
            TarjetaBateria()
        }
    }
}

@Composable
private fun TarjetaTurno(nombre: String?, turno: MiTurno) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(turno.nombre ?: nombre ?: "Chofer", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(Turno.textoEstado(turno.dia.estado), style = MaterialTheme.typography.titleMedium,
                color = if (turno.dia.estado == Turno.EN_SERVICIO) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.secondary)
            val u = turno.unidad
            Text(
                if (u == null) "Hoy no tienes unidad asignada. Pregunta en la base."
                else "Unidad ${u.numero ?: "—"} · ${listOfNotNull(u.modelo, u.color, u.placas).joinToString(" · ")}",
            )
            if (turno.turnoInicio != null && turno.turnoFin != null) {
                Text("Turno del sitio: ${turno.turnoInicio} a ${turno.turnoFin}", style = MaterialTheme.typography.bodySmall)
            }
            if (turno.dia.estado == Turno.SIN_LISTA) {
                Text("La base todavía no te pasa lista. Cuando lo haga, podrás compartir tu ubicación.",
                    style = MaterialTheme.typography.bodySmall)
            }
            if (turno.dia.minutosExcedidos > 0) {
                Text("Te pasaste ${turno.dia.minutosExcedidos} min de tu tiempo.", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Los viajes se atienden en Mi turno, en el navegador; la app sigue mandando la ubicación. */
@Composable
private fun TarjetaViajes() {
    val context = LocalContext.current
    var sinNavegador by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Mis viajes", style = MaterialTheme.typography.titleMedium)
            Text("Se abren en el navegador. La primera vez entra con tu mismo teléfono y contraseña; " +
                "esta app sigue compartiendo tu ubicación.", style = MaterialTheme.typography.bodySmall)
            Button(onClick = {
                sinNavegador = runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(MI_TURNO))) }.isFailure
            }, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Ver mis viajes") }
            if (sinNavegador) Text("No se pudo abrir el navegador. Entra a $MI_TURNO", color = MaterialTheme.colorScheme.error)
        }
    }
}

private const val MI_TURNO = "https://sierrasurenlinea.com.mx/admin/mi-turno"

@Composable
private fun TarjetaUbicacion(ui: UiEstado, turno: MiTurno, vm: ChoferViewModel) {
    val context = LocalContext.current
    val envio by ServicioUbicacion.estado.collectAsStateWithLifecycle()
    var mostrarAviso by remember { mutableStateOf(false) }

    // Primero ubicación; luego (Android 13+) notificaciones, para el aviso fijo y los avisos.
    val pedirNotificaciones = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        vm.cambiarCompartir(true)
    }
    val pedirUbicacion = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        val concedido = r[Manifest.permission.ACCESS_FINE_LOCATION] == true || r[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (!concedido) return@rememberLauncherForActivityResult
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pedirNotificaciones.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            vm.cambiarCompartir(true)
        }
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Compartir mi ubicación", style = MaterialTheme.typography.titleMedium)
                    Text("La base y tus pasajeros ven tu taxi en el mapa.", style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = ui.quiereCompartir,
                    enabled = !ui.cargando,
                    onCheckedChange = { quiere ->
                        when {
                            !quiere -> vm.cambiarCompartir(false)
                            ChoferViewModel.tienePermisoUbicacion(context.applicationContext as Application) ->
                                vm.cambiarCompartir(true)
                            else -> mostrarAviso = true
                        }
                    },
                )
            }
            Text(textoEnvio(ui, turno, envio.activo, envio.ultimoEnvio?.toEpochMilli(), envio.error),
                style = MaterialTheme.typography.bodyMedium)
        }
    }

    if (mostrarAviso) {
        // Aviso destacado que pide Google Play antes de solicitar la ubicación.
        AlertDialog(
            onDismissRequest = { mostrarAviso = false },
            title = { Text("Tu ubicación durante el turno") },
            text = {
                Text(
                    "Sierra Sur Chofer usa la ubicación de tu celular para que la base y tus pasajeros " +
                        "vean tu taxi en el mapa y para asignarte viajes cercanos.\n\n" +
                        "Solo se comparte mientras estás en servicio, aunque apagues la pantalla o uses otra app. " +
                        "Verás un aviso fijo mientras se comparte. Durante tu comida, un permiso o al terminar " +
                        "tu turno deja de compartirse.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    mostrarAviso = false
                    pedirUbicacion.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                }) { Text("Continuar") }
            },
            dismissButton = { TextButton(onClick = { mostrarAviso = false }) { Text("Ahora no") } },
        )
    }
}

@Composable
private fun textoEnvio(ui: UiEstado, turno: MiTurno, activo: Boolean, ultimoMs: Long?, error: String?): String {
    var ahora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            ahora = System.currentTimeMillis()
        }
    }
    return when {
        !ui.quiereCompartir -> "No estás compartiendo tu ubicación: tu taxi no aparece en el mapa."
        !Turno.trabajando(turno.dia.estado) -> "Se compartirá cuando estés en servicio."
        error != null -> "⚠️ $error"
        !activo -> "Iniciando…"
        ultimoMs == null -> "📡 Buscando tu ubicación…"
        else -> "📡 Compartiendo · último envío hace ${((ahora - ultimoMs) / 1000).coerceAtLeast(0)} s"
    }
}

@Composable
private fun Acciones(turno: MiTurno, cargando: Boolean, onAccion: (String, String?) -> Unit) {
    if (turno.acciones.isEmpty()) return
    var pidiendoMotivo by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        turno.acciones.forEach { accion ->
            val textoBoton = Turno.textoAccion(accion, turno.dia.estado) +
                if (accion == Turno.COMIDA) " (${turno.minutosComida} min)" else ""
            val alTocar: () -> Unit = {
                if (Turno.pideMotivo(accion)) {
                    pidiendoMotivo = accion
                } else {
                    onAccion(accion, null)
                }
            }
            if (accion == Turno.SALIDA) {
                OutlinedButton(onClick = alTocar, enabled = !cargando, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text(textoBoton)
                }
            } else {
                Button(onClick = alTocar, enabled = !cargando, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    Text(textoBoton, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }

    pidiendoMotivo?.let { accion ->
        var motivo by remember(accion) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pidiendoMotivo = null },
            title = { Text(Turno.textoAccion(accion)) },
            text = {
                OutlinedTextField(value = motivo, onValueChange = { if (it.length <= 200) motivo = it },
                    label = { Text("Motivo") }, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(enabled = motivo.isNotBlank(), onClick = {
                    pidiendoMotivo = null
                    onAccion(accion, motivo)
                }) { Text("Enviar") }
            },
            dismissButton = { TextButton(onClick = { pidiendoMotivo = null }) { Text("Cancelar") } },
        )
    }
}

/** Xiaomi, Oppo, Samsung y otros cierran apps para ahorrar batería: hay que excluir esta. */
@Composable
private fun TarjetaBateria() {
    val context = LocalContext.current
    if (sinRestriccionDeBateria(context)) return
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Evita que tu celular cierre la app", style = MaterialTheme.typography.titleMedium)
            Text("En la lista que se abre, busca \"Sierra Sur Chofer\" y elige \"No optimizar\" o \"Sin restricciones\".",
                style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }) { Text("Abrir ajustes de batería") }
        }
    }
}

private fun sinRestriccionDeBateria(context: Context): Boolean {
    val pm = context.getSystemService(PowerManager::class.java) ?: return true
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

@Composable
private fun TarjetaError(texto: String, onCerrar: () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(texto, Modifier.weight(1f), color = MaterialTheme.colorScheme.onErrorContainer)
            TextButton(onClick = onCerrar) { Text("OK") }
        }
    }
}
