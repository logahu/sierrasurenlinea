package mx.com.sierrasurenlinea.chofer.datos

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import mx.com.sierrasurenlinea.chofer.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Error que la pantalla puede mostrar tal cual. [codigo] es el HTTP, o 0 si no hubo respuesta. */
class ApiException(val codigo: Int, mensaje: String) : Exception(mensaje) {
    val sesionVencida: Boolean get() = codigo == 401
}

/**
 * Cliente de la API de Sierra Sur en Línea para el chofer. Usa los mismos endpoints que la
 * pantalla web del chofer:
 *
 *   POST   /auth/entrar         -> sesión (token JWT) con teléfono y contraseña
 *   GET    /chofer/hoy          -> turno, unidad y acciones permitidas
 *   POST   /chofer/estado       -> comida, permiso, regreso o salida
 *   POST   /chofer/ubicacion    -> última posición (204); 409 si no está en servicio
 *   DELETE /chofer/ubicacion    -> el taxi deja de verse en el mapa
 */
class Api(private val base: String) {

    private val json = Json { ignoreUnknownKeys = true }
    private val tipoJson = "application/json; charset=utf-8".toMediaType()

    // El backend en Render (plan gratuito) tarda hasta ~1 min en despertar: tiempos generosos.
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(70, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    /** [telefono] ya normalizado a 10 dígitos (ver [Telefono.normalizar]). */
    suspend fun entrar(telefono: String, contrasena: String): Sesion =
        pedir("/auth/entrar", null, "POST", cuerpo(EntrarRequest(telefono, contrasena)))
            .let { json.decodeFromString(Sesion.serializer(), it) }

    suspend fun hoy(token: String): MiTurno =
        pedir("/chofer/hoy", token, "GET", null).let { json.decodeFromString(MiTurno.serializer(), it) }

    suspend fun estado(token: String, tipo: String, motivo: String?): MiTurno =
        pedir("/chofer/estado", token, "POST", cuerpo(MovimientoNuevo(tipo, motivo?.takeIf { it.isNotBlank() })))
            .let { json.decodeFromString(MiTurno.serializer(), it) }

    suspend fun ubicacion(token: String, u: MiUbicacion) {
        pedir("/chofer/ubicacion", token, "POST", cuerpo(u))
    }

    suspend fun dejarDeCompartir(token: String) {
        pedir("/chofer/ubicacion", token, "DELETE", null)
    }

    private inline fun <reified T> cuerpo(valor: T): RequestBody =
        json.encodeToString(kotlinx.serialization.serializer<T>(), valor).toRequestBody(tipoJson)

    private suspend fun pedir(ruta: String, token: String?, metodo: String, cuerpo: RequestBody?): String =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url(base.trimEnd('/') + ruta)
                .method(metodo, cuerpo)
                .header("Accept", "application/json")
                // El servidor distingue por aquí la sesión de la app de la del navegador (AuthResource).
                .header("User-Agent", "SierraSurChofer/${BuildConfig.VERSION_NAME}")
                .apply { if (token != null) header("Authorization", "Bearer $token") }
                .build()
            try {
                http.newCall(req).execute().use { r ->
                    val texto = r.body?.string().orEmpty()
                    if (r.isSuccessful) return@withContext texto
                    throw ApiException(r.code, mensajeDe(r.code, texto))
                }
            } catch (e: IOException) {
                throw ApiException(0, "Sin conexión con el servidor. Revisa tu señal e intenta de nuevo.")
            }
        }

    private fun mensajeDe(codigo: Int, texto: String): String {
        val delServidor = runCatching { json.decodeFromString(MensajeError.serializer(), texto).mensaje }.getOrNull()
        if (!delServidor.isNullOrBlank()) return delServidor
        return when (codigo) {
            401 -> "Tu sesión terminó. Vuelve a entrar."
            403 -> "Esta cuenta no es de chofer."
            else -> "El servidor respondió con un error ($codigo)."
        }
    }
}
