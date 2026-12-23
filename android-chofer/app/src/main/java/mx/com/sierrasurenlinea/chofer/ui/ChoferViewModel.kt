package mx.com.sierrasurenlinea.chofer.ui

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import mx.com.sierrasurenlinea.chofer.app
import mx.com.sierrasurenlinea.chofer.datos.ApiException
import mx.com.sierrasurenlinea.chofer.datos.MiTurno
import mx.com.sierrasurenlinea.chofer.datos.Telefono
import mx.com.sierrasurenlinea.chofer.datos.Turno
import mx.com.sierrasurenlinea.chofer.ubicacion.ServicioUbicacion

/** Todo lo que dibuja la app. */
data class UiEstado(
    val iniciando: Boolean = true,
    val conSesion: Boolean = false,
    val nombre: String? = null,
    val turno: MiTurno? = null,
    val quiereCompartir: Boolean = false,
    val cargando: Boolean = false,
    val error: String? = null,
)

class ChoferViewModel(application: Application) : AndroidViewModel(application) {

    private val api = application.app.api
    private val store = application.app.sesion

    private val _ui = MutableStateFlow(UiEstado())
    val ui: StateFlow<UiEstado> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            val s = store.actual()
            if (s == null || s.vencida()) {
                if (s != null) store.cerrar()
                _ui.value = UiEstado(iniciando = false)
            } else {
                _ui.value = UiEstado(iniciando = false, conSesion = true, nombre = s.nombre, quiereCompartir = s.quiereCompartir)
                refrescar()
            }
        }
    }

    fun entrar(telefono: String, contrasena: String) = trabajo {
        val numero = Telefono.normalizar(telefono)
            ?: throw ApiException(400, "Escribe los 10 dígitos de tu celular.")
        val sesion = api.entrar(numero, contrasena)
        val rol = sesion.usuario?.rol
        if (rol != null && rol != "CHOFER") {
            throw ApiException(403, "Esta cuenta no es de chofer. Usa la cuenta que te dio la base.")
        }
        store.guardar(sesion)
        _ui.update { it.copy(conSesion = true, nombre = sesion.usuario?.nombre) }
        cargarTurno(store.actual()?.token ?: return@trabajo)
    }

    /** Vuelve a leer el turno (al abrir la app y al tocar "Actualizar"). */
    fun refrescar() = trabajo {
        val s = store.actual()
        if (s == null) {
            // El servicio cerró la sesión (venció o el chofer entró en otro celular): a la entrada.
            _ui.value = UiEstado(iniciando = false, error = ServicioUbicacion.estado.value.error)
            return@trabajo
        }
        cargarTurno(s.token)
    }

    /** Comida, permiso, regreso o salida. */
    fun accion(tipo: String, motivo: String? = null) = trabajo {
        val s = store.actual() ?: return@trabajo
        val turno = api.estado(s.token, tipo, motivo)
        _ui.update { it.copy(turno = turno) }
        sincronizarServicio()
    }

    /** El chofer prende o apaga "Compartir mi ubicación". Prender solo con el permiso ya dado. */
    fun cambiarCompartir(valor: Boolean) = trabajo {
        store.quiereCompartir(valor)
        _ui.update { it.copy(quiereCompartir = valor) }
        if (!valor) {
            ServicioUbicacion.detener(getApplication<Application>())
            store.actual()?.let { api.dejarDeCompartir(it.token) }
        } else {
            sincronizarServicio()
        }
    }

    fun salir() = trabajo {
        ServicioUbicacion.detener(getApplication<Application>())
        store.actual()?.let { runCatching { api.dejarDeCompartir(it.token) } }
        store.cerrar()
        _ui.value = UiEstado(iniciando = false)
    }

    fun limpiarError() = _ui.update { it.copy(error = null) }

    private suspend fun cargarTurno(token: String) {
        val turno = api.hoy(token)
        val s = store.actual()
        _ui.update { it.copy(turno = turno, quiereCompartir = s?.quiereCompartir ?: false) }
        sincronizarServicio()
    }

    /** Enciende o apaga el servicio según el estado del turno y lo que quiere el chofer. */
    private fun sincronizarServicio() {
        val estado = _ui.value.turno?.dia?.estado ?: return
        val app = getApplication<Application>()
        if (Turno.debeCompartir(estado, _ui.value.quiereCompartir) && tienePermisoUbicacion(app)) {
            ServicioUbicacion.iniciar(app)
        } else {
            ServicioUbicacion.detener(app)
        }
    }

    private fun trabajo(bloque: suspend () -> Unit) {
        viewModelScope.launch {
            _ui.update { it.copy(cargando = true, error = null) }
            try {
                bloque()
            } catch (e: ApiException) {
                if (e.sesionVencida && _ui.value.conSesion) {
                    ServicioUbicacion.detener(getApplication<Application>())
                    store.cerrar()
                    _ui.value = UiEstado(iniciando = false, error = e.message)
                } else {
                    _ui.update { it.copy(error = e.message) }
                }
            } finally {
                _ui.update { it.copy(cargando = false) }
            }
        }
    }

    companion object {
        fun tienePermisoUbicacion(app: Application): Boolean =
            ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
}
