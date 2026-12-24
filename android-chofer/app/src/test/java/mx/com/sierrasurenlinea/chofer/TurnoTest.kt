package mx.com.sierrasurenlinea.chofer

import mx.com.sierrasurenlinea.chofer.datos.Turno
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnoTest {

    @Test
    fun comparteSoloEnServicioYSiElChoferQuiere() {
        assertTrue(Turno.debeCompartir(Turno.EN_SERVICIO, quiereCompartir = true))
        assertFalse(Turno.debeCompartir(Turno.EN_SERVICIO, quiereCompartir = false))
        assertTrue(Turno.debeCompartir(Turno.OCUPADO, quiereCompartir = true))
    }

    @Test
    fun noComparteEnComidaPermisoNiFueraDeTurno() {
        listOf(Turno.COMIDA, Turno.PERMISO, Turno.SIN_LISTA, Turno.FALTA, Turno.TERMINO).forEach {
            assertFalse(it, Turno.debeCompartir(it, quiereCompartir = true))
        }
    }

    @Test
    fun soloElPermisoPideMotivo() {
        assertTrue(Turno.pideMotivo(Turno.PERMISO))
        assertFalse(Turno.pideMotivo(Turno.COMIDA))
        assertFalse(Turno.pideMotivo(Turno.SALIDA))
    }

    @Test
    fun textosConocidosYDesconocidos() {
        assertEquals("En servicio", Turno.textoEstado(Turno.EN_SERVICIO))
        assertEquals("OTRO", Turno.textoEstado("OTRO"))
        assertEquals("Ya regresé", Turno.textoAccion(Turno.REGRESO))
        assertEquals("Ya quedé libre", Turno.textoAccion(Turno.REGRESO, Turno.OCUPADO))
    }
}
