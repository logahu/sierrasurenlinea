package mx.com.sierrasurenlinea.chofer.ubicacion

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.com.sierrasurenlinea.chofer.ChoferApp
import mx.com.sierrasurenlinea.chofer.R
import mx.com.sierrasurenlinea.chofer.app
import mx.com.sierrasurenlinea.chofer.datos.ApiException
import mx.com.sierrasurenlinea.chofer.datos.MiUbicacion
import mx.com.sierrasurenlinea.chofer.ui.MainActivity
import java.time.Instant

/** Lo que la pantalla muestra del envío de la ubicación. */
data class EstadoEnvio(
    val activo: Boolean = false,
    val ultimoEnvio: Instant? = null,
    val error: String? = null,
)

/**
 * Servicio en primer plano (tipo "location") que manda la ubicación del chofer cada ~10 s
 * mientras está en servicio, aunque apague la pantalla o cambie de app. Android lo mantiene
 * vivo porque muestra una notificación fija.
 *
 * Se arranca solo desde la app abierta (el chofer toca "Compartir"), por eso no necesita el
 * permiso de ubicación en segundo plano. Si Android lo reinicia solo, no puede volver a tomar
 * la ubicación desde segundo plano: entonces avisa al chofer para que abra la app.
 */
class ServicioUbicacion : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pendientes = Channel<Location>(Channel.CONFLATED)
    private val fused by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private var escuchando = false

    private val callback = object : LocationCallback() {
        override fun onLocationResult(r: LocationResult) {
            r.lastLocation?.let { pendientes.trySend(it) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACCION_DETENER) {
            detenerPorElChofer()
            return START_NOT_STICKY
        }
        if (!tienePermiso()) {
            avisar("Activa el permiso de ubicación para compartir tu taxi.")
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            ServiceCompat.startForeground(this, ID_NOTIFICACION, notificacionFija(), tipoServicio())
        } catch (e: Exception) {
            // Android no deja empezar a usar la ubicación desde segundo plano (p. ej. si el
            // sistema reinició el servicio). El chofer tiene que abrir la app.
            avisar("Dejaste de compartir tu ubicación. Abre la app para volver a compartir.")
            stopSelf()
            return START_NOT_STICKY
        }
        empezar()
        return START_STICKY
    }

    @SuppressLint("MissingPermission") // tienePermiso() se revisó antes de llamar aquí.
    private fun empezar() {
        if (escuchando) return
        escuchando = true
        _estado.update { it.copy(activo = true, error = null) }

        val peticion = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, INTERVALO_MS)
            .setMinUpdateIntervalMillis(INTERVALO_MS / 2)
            .build()
        fused.requestLocationUpdates(peticion, callback, Looper.getMainLooper())

        scope.launch {
            for (loc in pendientes) enviar(loc)
        }
    }

    private suspend fun enviar(loc: Location) {
        val sesion = app.sesion.actual()
        if (sesion == null || sesion.vencida()) {
            avisar("Tu sesión terminó. Abre la app y vuelve a entrar para compartir tu ubicación.")
            stopSelf()
            return
        }
        val datos = MiUbicacion(
            lat = loc.latitude,
            lng = loc.longitude,
            precision = if (loc.hasAccuracy()) loc.accuracy.toDouble() else null,
            rumbo = if (loc.hasBearing()) loc.bearing.toDouble() else null,
            velocidad = if (loc.hasSpeed()) loc.speed.toDouble() else null,
        )
        try {
            app.api.ubicacion(sesion.token, datos)
            _estado.update { it.copy(ultimoEnvio = Instant.now(), error = null) }
        } catch (e: ApiException) {
            when (e.codigo) {
                401 -> {
                    // Sesión vencida o el chofer entró en otro celular (sesión única): el servidor dice cuál.
                    avisar(e.message ?: "Tu sesión terminó. Abre la app y vuelve a entrar para compartir tu ubicación.")
                    app.sesion.cerrar()
                    stopSelf()
                }
                409 -> {
                    // Ya no está en servicio (comida, permiso o fin de turno). La pantalla vuelve
                    // a encender el servicio cuando el chofer regresa.
                    avisar(e.message ?: "Ya no estás en servicio: dejamos de compartir tu ubicación.")
                    stopSelf()
                }
                // Sin señal u otro error: se reintenta con la siguiente ubicación.
                else -> _estado.update { it.copy(error = e.message) }
            }
        }
    }

    /** El chofer tocó "Dejar de compartir" en la notificación. */
    private fun detenerPorElChofer() {
        scope.launch {
            try {
                app.sesion.quiereCompartir(false)
                app.sesion.actual()?.let { runCatching { app.api.dejarDeCompartir(it.token) } }
            } finally {
                stopSelf()
            }
        }
    }

    override fun onDestroy() {
        if (escuchando) fused.removeLocationUpdates(callback)
        escuchando = false
        pendientes.close()
        scope.cancel()
        _estado.update { it.copy(activo = false) }
        super.onDestroy()
    }

    private fun tienePermiso(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun tipoServicio(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0

    private fun abrirApp(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun notificacionFija(): Notification {
        val detener = PendingIntent.getService(
            this, 1,
            Intent(this, ServicioUbicacion::class.java).setAction(ACCION_DETENER),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, ChoferApp.CANAL_SERVICIO)
            .setSmallIcon(R.drawable.ic_taxi)
            .setContentTitle("En servicio")
            .setContentText("Compartiendo tu ubicación con la base y tus pasajeros")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(abrirApp())
            .addAction(0, "Dejar de compartir", detener)
            .build()
    }

    @SuppressLint("MissingPermission") // Se revisa el permiso de notificaciones justo antes.
    private fun avisar(texto: String) {
        _estado.update { it.copy(error = texto) }
        val puede = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (!puede) return
        val n = NotificationCompat.Builder(this, ChoferApp.CANAL_AVISOS)
            .setSmallIcon(R.drawable.ic_taxi)
            .setContentTitle("Sierra Sur Chofer")
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setAutoCancel(true)
            .setContentIntent(abrirApp())
            .build()
        NotificationManagerCompat.from(this).notify(ID_AVISO, n)
    }

    companion object {
        private const val ID_NOTIFICACION = 10
        private const val ID_AVISO = 11
        private const val INTERVALO_MS = 10_000L
        private const val ACCION_DETENER = "mx.com.sierrasurenlinea.chofer.DETENER"

        private val _estado = MutableStateFlow(EstadoEnvio())
        val estado: StateFlow<EstadoEnvio> = _estado.asStateFlow()

        /** Llamar solo con la app abierta y el permiso de ubicación concedido. */
        fun iniciar(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, ServicioUbicacion::class.java))
        }

        fun detener(context: Context) {
            context.stopService(Intent(context, ServicioUbicacion::class.java))
        }
    }
}
