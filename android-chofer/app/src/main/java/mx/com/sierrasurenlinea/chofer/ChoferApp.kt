package mx.com.sierrasurenlinea.chofer

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import mx.com.sierrasurenlinea.chofer.datos.Api
import mx.com.sierrasurenlinea.chofer.datos.SesionStore

/** Arma las piezas compartidas (API y sesión) y los canales de notificación. */
class ChoferApp : Application() {

    lateinit var api: Api
        private set
    lateinit var sesion: SesionStore
        private set

    override fun onCreate() {
        super.onCreate()
        api = Api(BuildConfig.API_URL)
        sesion = SesionStore(this)
        crearCanales()
    }

    private fun crearCanales() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CANAL_SERVICIO, getString(R.string.canal_servicio), NotificationManager.IMPORTANCE_LOW)
                .apply { description = getString(R.string.canal_servicio_desc) },
        )
        nm.createNotificationChannel(
            NotificationChannel(CANAL_AVISOS, getString(R.string.canal_avisos), NotificationManager.IMPORTANCE_HIGH)
                .apply { description = getString(R.string.canal_avisos_desc) },
        )
    }

    companion object {
        const val CANAL_SERVICIO = "servicio"
        const val CANAL_AVISOS = "avisos"
    }
}

val Context.app: ChoferApp get() = applicationContext as ChoferApp
