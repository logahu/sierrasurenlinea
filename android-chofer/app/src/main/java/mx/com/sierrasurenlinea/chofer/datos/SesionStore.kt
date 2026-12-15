package mx.com.sierrasurenlinea.chofer.datos

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant

private val Context.datos by preferencesDataStore(name = "sesion")

/** Lo que la app recuerda entre aperturas: la sesión y si el chofer quiere compartir su ubicación. */
data class SesionLocal(
    val token: String,
    val expira: Instant?,
    val nombre: String?,
    val quiereCompartir: Boolean,
) {
    fun vencida(ahora: Instant = Instant.now()): Boolean = expira != null && !ahora.isBefore(expira)
}

/**
 * Guarda la sesión en DataStore, dentro del almacenamiento privado de la app (y con
 * allowBackup=false, para que no se copie a respaldos). Antes de publicar conviene cifrarla.
 */
class SesionStore(private val context: Context) {

    private object Claves {
        val token = stringPreferencesKey("token")
        val expira = stringPreferencesKey("expira")
        val nombre = stringPreferencesKey("nombre")
        val compartir = booleanPreferencesKey("compartir")
    }

    val sesion: Flow<SesionLocal?> = context.datos.data.map { it.aSesion() }

    suspend fun actual(): SesionLocal? = sesion.first()

    suspend fun guardar(s: Sesion) {
        context.datos.edit {
            it[Claves.token] = s.token
            if (s.expira != null) it[Claves.expira] = s.expira else it.remove(Claves.expira)
            val nombre = s.usuario?.nombre
            if (nombre != null) it[Claves.nombre] = nombre else it.remove(Claves.nombre)
        }
    }

    suspend fun quiereCompartir(valor: Boolean) {
        context.datos.edit { it[Claves.compartir] = valor }
    }

    suspend fun cerrar() {
        context.datos.edit { it.clear() }
    }

    private fun Preferences.aSesion(): SesionLocal? {
        val token = this[Claves.token] ?: return null
        return SesionLocal(
            token = token,
            expira = this[Claves.expira]?.let { runCatching { Instant.parse(it) }.getOrNull() },
            nombre = this[Claves.nombre],
            quiereCompartir = this[Claves.compartir] ?: false,
        )
    }
}
