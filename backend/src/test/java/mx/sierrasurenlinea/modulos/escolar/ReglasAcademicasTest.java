package mx.sierrasurenlinea.modulos.escolar;

import jakarta.ws.rs.WebApplicationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pruebas unitarias de la escala y los promedios de la boleta. */
class ReglasAcademicasTest {

    private static BigDecimal p(String x) {
        return new BigDecimal(x);
    }

    @Test
    void escalaDeCincoADiezConUnDecimal() {
        assertEquals(p("8.0"), ReglasAcademicas.valor(p("8")));
        assertEquals(p("9.5"), ReglasAcademicas.valor(p("9.50")));
        assertNull(ReglasAcademicas.valor(null));
        assertThrows(WebApplicationException.class, () -> ReglasAcademicas.valor(p("4.9")));
        assertThrows(WebApplicationException.class, () -> ReglasAcademicas.valor(p("10.1")));
        assertThrows(WebApplicationException.class, () -> ReglasAcademicas.valor(p("8.25")));
    }

    @Test
    void promediosTruncadosComoEnLaBoleta() {
        assertEquals(p("8.9"), ReglasAcademicas.promedio(List.of(p("9"), p("8.9"), p("9.0"))), "8.966… se trunca a 8.9");
        assertEquals(p("7.5"), ReglasAcademicas.promedio(Arrays.asList(p("7"), null, p("8"))), "lo vacío no cuenta");
        assertNull(ReglasAcademicas.promedio(Arrays.asList(null, null)));
    }

    @Test
    void menosDeSeisEsReprobatoria() {
        assertTrue(ReglasAcademicas.reprobada(p("5.9")));
        assertFalse(ReglasAcademicas.reprobada(p("6.0")));
        assertFalse(ReglasAcademicas.reprobada(null));
    }
}
