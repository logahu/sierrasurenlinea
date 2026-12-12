package mx.sierrasurenlinea.modulos.lealtad;

import jakarta.ws.rs.WebApplicationException;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.EdicionConfiguracion;
import mx.sierrasurenlinea.modulos.lealtad.LealtadDtos.EdicionRecompensa;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Pruebas unitarias (sin Quarkus ni base de datos) de las reglas de {@link ProgramaLealtad}. */
class ProgramaLealtadTest {

    private static EdicionConfiguracion config(boolean activo, boolean sellos, boolean puntos) {
        return new EdicionConfiguracion(activo, sellos, 10, null, puntos, 10, null);
    }

    @Test
    void unProgramaActivoNecesitaSellosOPuntos() {
        WebApplicationException e = assertThrows(WebApplicationException.class,
                () -> ProgramaLealtad.validar(config(true, false, false)));
        assertEquals(400, e.getResponse().getStatus());
        assertDoesNotThrow(() -> ProgramaLealtad.validar(config(true, true, false)));
        assertDoesNotThrow(() -> ProgramaLealtad.validar(config(false, false, false)));
    }

    @Test
    void laBitacoraDiceSiSeActivoSeApagoOSoloCambio() {
        assertEquals("Activó el programa de lealtad", ProgramaLealtad.accion(false, true));
        assertEquals("Desactivó el programa de lealtad", ProgramaLealtad.accion(true, false));
        assertEquals("Cambió el programa de lealtad", ProgramaLealtad.accion(true, true));
    }

    @Test
    void unAjusteNoDejaElSaldoEnNegativo() {
        Lealtad.Saldo s = new Lealtad.Saldo(5, 2, 10, 0, 8);
        assertDoesNotThrow(() -> ProgramaLealtad.validarAjuste(s, -5, -2));
        WebApplicationException e = assertThrows(WebApplicationException.class,
                () -> ProgramaLealtad.validarAjuste(s, -6, 0));
        assertEquals(409, e.getResponse().getStatus());
        assertThrows(WebApplicationException.class, () -> ProgramaLealtad.validarAjuste(s, 0, -3));
    }

    @Test
    void elPremioSeGuardaLimpio() {
        Recompensa r = new Recompensa();
        ProgramaLealtad.aplicar(r, new EdicionRecompensa("  Corte gratis ", "   ", 100, null, " ", true, 2));
        assertEquals("Corte gratis", r.nombre);
        assertNull(r.descripcion);
        assertNull(r.fotoUrl);
        assertEquals(100, r.puntos);
        assertEquals(2, r.orden);
    }
}
