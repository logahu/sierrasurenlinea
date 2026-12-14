package mx.sierrasurenlinea.modulos.escolar;

import jakarta.ws.rs.WebApplicationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Pruebas unitarias (sin Quarkus ni base de datos) de las cuentas de la cobranza. */
class ReglasDeCobranzaTest {

    private static BigDecimal p(String x) {
        return new BigDecimal(x);
    }

    @Test
    void periodosYVencimientos() {
        YearMonth sep = ReglasDeCobranza.periodo(" 2026-09 ");
        assertEquals("septiembre 2026", ReglasDeCobranza.mes(sep));
        assertEquals(LocalDate.of(2026, 9, 10), ReglasDeCobranza.vencimiento(sep, 10));
        assertThrows(WebApplicationException.class, () -> ReglasDeCobranza.periodo("09/2026"));
        assertThrows(WebApplicationException.class, () -> ReglasDeCobranza.periodo("2026-13"));
    }

    @Test
    void becasYRecargosRedondeanAlCentavo() {
        assertEquals(p("1000.00"), ReglasDeCobranza.descuento(p("2000"), p("50")));
        assertEquals(p("333.33"), ReglasDeCobranza.descuento(p("1000"), p("33.333")));
        assertEquals(p("2000.00"), ReglasDeCobranza.descuento(p("2000"), p("100")));
        assertEquals(p("0.00"), ReglasDeCobranza.descuento(p("2000"), null));
        assertEquals(p("160.00"), ReglasDeCobranza.recargo(p("100"), p("3"), p("2000")));
        assertEquals(p("0.00"), ReglasDeCobranza.recargo(p("100"), p("3"), p("0")), "sin saldo no hay recargo");
    }

    @Test
    void unPagoCubreLoMasAntiguoPrimero() {
        assertEquals(List.of(p("2100.00"), p("350.00"), p("50.00")),
                ReglasDeCobranza.repartir(p("2500"), List.of(p("2100"), p("350"), p("2000"))));
        assertEquals(List.of(p("100.00"), p("0.00")), ReglasDeCobranza.repartir(p("100"), List.of(p("2100"), p("350"))));
        WebApplicationException e = assertThrows(WebApplicationException.class,
                () -> ReglasDeCobranza.repartir(p("500"), List.of(p("100"), p("200"))));
        assertEquals(409, e.getResponse().getStatus());
        assertThrows(WebApplicationException.class, () -> ReglasDeCobranza.repartir(p("0"), List.of(p("100"))));
    }
}
