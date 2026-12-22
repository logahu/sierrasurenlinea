package mx.com.sierrasurenlinea.chofer

import mx.com.sierrasurenlinea.chofer.datos.Telefono
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TelefonoTest {

    @Test
    fun aceptaDiezDigitosConEspaciosOGuiones() {
        assertEquals("9511234567", Telefono.normalizar("9511234567"))
        assertEquals("9511234567", Telefono.normalizar("951 123 4567"))
        assertEquals("9511234567", Telefono.normalizar("(951) 123-4567"))
    }

    @Test
    fun quitaLadaDeMexico() {
        assertEquals("9511234567", Telefono.normalizar("+52 951 123 4567"))
        assertEquals("9511234567", Telefono.normalizar("521 951 123 4567"))
    }

    @Test
    fun rechazaNumerosIncompletosOCorreos() {
        assertNull(Telefono.normalizar("951 123 456"))
        assertNull(Telefono.normalizar("95112345678"))
        assertNull(Telefono.normalizar("chofer@ejemplo.com"))
        assertNull(Telefono.normalizar(""))
    }

    @Test
    fun laEntradaSoloAceptaCaracteresDeTelefono() {
        assertEquals("+52 951-123", Telefono.limpiarEntrada("+52 951-123abc"))
        assertEquals("951", Telefono.limpiarEntrada("9+5@1"))
    }
}
