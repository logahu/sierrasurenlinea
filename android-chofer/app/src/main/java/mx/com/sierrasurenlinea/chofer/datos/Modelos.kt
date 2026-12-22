package mx.com.sierrasurenlinea.chofer.datos

import kotlinx.serialization.Serializable

/*
 * Copias de los DTO del backend (Quarkus). El JSON se lee con ignoreUnknownKeys, así que
 * aquí solo están los campos que usa la app; si el backend agrega campos no se rompe nada.
 *
 *   EntrarRequest / SesionDto -> plataforma/seguridad/resource/AuthResource.java
 *   MiTurno / MiUbicacion     -> modulos/taxis/ChoferResource.java
 *   MovimientoNuevo           -> modulos/taxis/TaxiDtos.java
 */

/** El backend llama "correo" al campo, pero acepta ahí el teléfono de 10 dígitos o el correo. */
@Serializable
data class EntrarRequest(val correo: String, val contrasena: String)

@Serializable
data class Usuario(
    val id: Long? = null,
    val nombre: String? = null,
    val rol: String? = null,
    val negocioSlug: String? = null,
)

@Serializable
data class Sesion(
    val token: String,
    /** Instante ISO-8601 en que vence el token. */
    val expira: String? = null,
    val usuario: Usuario? = null,
)

@Serializable
data class Unidad(
    val id: Long? = null,
    val numero: String? = null,
    val placas: String? = null,
    val modelo: String? = null,
    val color: String? = null,
)

@Serializable
data class EstadoDia(
    /** SIN_LISTA, EN_SERVICIO, COMIDA, PERMISO, FALTA o TERMINO (ver Asistencia.java). */
    val estado: String = Turno.SIN_LISTA,
    val desde: String? = null,
    val motivo: String? = null,
    val comidaUsada: Boolean = false,
    val comidaVence: String? = null,
    val minutosExcedidos: Long = 0,
)

@Serializable
data class MiTurno(
    val sitio: String? = null,
    val sitioSlug: String? = null,
    val color: String? = null,
    val turnoInicio: String? = null,
    val turnoFin: String? = null,
    val enTurno: Boolean = false,
    val unidad: Unidad? = null,
    val esTitular: Boolean = false,
    val nombre: String? = null,
    val dia: EstadoDia = EstadoDia(),
    /** Movimientos que el chofer puede registrar ahora: COMIDA, PERMISO, REGRESO o SALIDA. */
    val acciones: List<String> = emptyList(),
    val minutosComida: Int = 60,
)

@Serializable
data class MovimientoNuevo(val tipo: String, val motivo: String? = null)

@Serializable
data class MiUbicacion(
    val lat: Double,
    val lng: Double,
    val precision: Double? = null,
    val rumbo: Double? = null,
    val velocidad: Double? = null,
)

@Serializable
data class MensajeError(val mensaje: String? = null)
