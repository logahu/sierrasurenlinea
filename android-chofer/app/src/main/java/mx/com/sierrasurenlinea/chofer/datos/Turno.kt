package mx.com.sierrasurenlinea.chofer.datos

/**
 * Reglas del turno que la app necesita saber. Son las mismas de Asistencia.java del backend:
 *
 *   SIN_LISTA ──LLEGADA (base)──▶ EN_SERVICIO ──COMIDA──▶ COMIDA ──REGRESO──▶ EN_SERVICIO
 *                                    │  └──PERMISO──▶ PERMISO ──REGRESO──┘
 *                                    │  └──OCUPADO──▶ OCUPADO ──REGRESO──┘
 *                                    └──SALIDA──▶ TERMINO
 *
 * La lista (LLEGADA) y las faltas las marca la base; el chofer registra comida, permiso,
 * regreso y salida. El backend solo acepta la ubicación mientras el chofer está EN_SERVICIO
 * u OCUPADO (o trae un viaje en curso).
 */
object Turno {
    const val SIN_LISTA = "SIN_LISTA"
    const val EN_SERVICIO = "EN_SERVICIO"
    const val COMIDA = "COMIDA"
    const val PERMISO = "PERMISO"
    const val OCUPADO = "OCUPADO"
    const val REGRESO = "REGRESO"
    const val SALIDA = "SALIDA"
    const val FALTA = "FALTA"
    const val TERMINO = "TERMINO"

    /** ¿La app debe estar mandando la ubicación? Solo si el chofer lo pidió y está en servicio. */
    fun debeCompartir(estado: String, quiereCompartir: Boolean): Boolean =
        quiereCompartir && trabajando(estado)

    /** En servicio, libre u ocupado con pasaje de la calle. */
    fun trabajando(estado: String): Boolean = estado == EN_SERVICIO || estado == OCUPADO

    fun textoEstado(estado: String): String = when (estado) {
        SIN_LISTA -> "Sin pasar lista"
        EN_SERVICIO -> "En servicio"
        COMIDA -> "En comida"
        PERMISO -> "Con permiso"
        OCUPADO -> "Ocupado"
        FALTA -> "Falta"
        TERMINO -> "Turno terminado"
        else -> estado
    }

    fun textoAccion(accion: String, estado: String = EN_SERVICIO): String = when (accion) {
        COMIDA -> "Salir a comer"
        PERMISO -> "Pedir permiso"
        OCUPADO -> "Subí pasaje: ocupado"
        REGRESO -> if (estado == OCUPADO) "Ya quedé libre" else "Ya regresé"
        SALIDA -> "Terminar mi turno"
        else -> accion
    }

    /** El permiso necesita un motivo (el backend lo guarda en la bitácora del sitio). */
    fun pideMotivo(accion: String): Boolean = accion == PERMISO
}
