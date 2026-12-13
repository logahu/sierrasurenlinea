package mx.sierrasurenlinea.plataforma.catalogo;

import jakarta.ws.rs.WebApplicationException;
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.TipoNegocio;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Pruebas unitarias (sin Quarkus ni base de datos) de las reglas del alta de negocios. */
class ReglasAltaDeNegociosTest {

    private static int estado(Runnable r) {
        return assertThrows(WebApplicationException.class, r::run).getResponse().getStatus();
    }

    @Test
    void laDireccionSaleDelNombreSinAcentosNiSignos() {
        assertEquals("consultorio-dental-sonrisa", AltaDeNegocios.slugDe("Consultorio Dental «Sonrisa»"));
        assertEquals("fonda-dona-mary", AltaDeNegocios.slugDe("  Fonda Doña Mary! "));
        assertEquals("negocio", AltaDeNegocios.slugDe("¡¡ !!"));
        assertEquals(60, AltaDeNegocios.slugDe("a".repeat(80)).length());
    }

    @Test
    void laDireccionEscritaTieneFormatoYNoChocaConElSitio() {
        assertEquals(400, estado(() -> AltaDeNegocios.slugValido("Con Espacios")));
        assertEquals(400, estado(() -> AltaDeNegocios.slugValido("ab")));
        assertEquals(400, estado(() -> AltaDeNegocios.slugValido("-guion")));
        assertEquals(400, estado(() -> AltaDeNegocios.slugValido("tianguis")));
    }

    @Test
    void losModulosSeValidanYTransporteLlevaTaxis() {
        assertEquals(List.of(Modulo.AGENDA), List.copyOf(AltaDeNegocios.modulos(List.of(" Agenda ", "agenda"), "belleza")));
        assertEquals(List.of(Modulo.TAXIS), List.copyOf(AltaDeNegocios.modulos(null, "transporte")));
        assertEquals(400, estado(() -> AltaDeNegocios.modulos(List.of("cohetes"), "belleza")));
    }

    @Test
    void tipoYColorTienenValoresPorOmision() {
        assertEquals(TipoNegocio.VENTA, AltaDeNegocios.tipo(null));
        assertEquals(TipoNegocio.RENTA, AltaDeNegocios.tipo("renta"));
        assertEquals(400, estado(() -> AltaDeNegocios.tipo("trueque")));
        assertEquals(AltaDeNegocios.COLOR, AltaDeNegocios.color(" "));
        assertEquals("#abcdef", AltaDeNegocios.color("#ABCDEF"));
        assertEquals(400, estado(() -> AltaDeNegocios.color("azul")));
    }
}
