package mx.sierrasurenlinea.modulos.taxis;

import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pruebas unitarias (sin Quarkus ni base de datos) de las reglas puras de {@link Flota}. */
class FlotaTest {

    private static TaxiUnidad unidad(String numero) {
        TaxiUnidad u = new TaxiUnidad();
        u.numero = numero;
        u.activa = true;
        return u;
    }

    @Test
    void lasUnidadesSeOrdenanPorNumeroYLasDemasAlfabeticamente() {
        List<TaxiUnidad> unidades = new ArrayList<>(Stream.of("10", "2", "1").map(FlotaTest::unidad).toList());
        unidades.sort(Flota::porNumero);
        assertEquals(List.of("1", "2", "10"), unidades.stream().map(u -> u.numero).toList());

        List<TaxiUnidad> conLetras = new ArrayList<>(Stream.of("B7", "A12").map(FlotaTest::unidad).toList());
        conLetras.sort(Flota::porNumero);
        assertEquals(List.of("A12", "B7"), conLetras.stream().map(u -> u.numero).toList());
    }

    @Test
    void laDescripcionDeLaUnidadDiceLoQueCambioParaLaBitacora() {
        TaxiUnidad u = unidad("7");
        assertEquals("número 7, titular sin asignar", Flota.describir(u));

        Usuario titular = new Usuario();
        titular.nombre = "Ana";
        u.placas = "ABC123";
        u.modelo = "Tsuru";
        u.color = "Blanco";
        u.titular = titular;
        u.activa = false;
        assertEquals("número 7, placas ABC123, Tsuru, Blanco, titular Ana, fuera de servicio", Flota.describir(u));
    }

    @Test
    void laDescripcionDelChoferIncluyeLicenciaYAcceso() {
        Usuario u = new Usuario();
        u.nombre = "Beto";
        u.telefono = "9511234567";
        u.activo = true;
        TaxiChofer f = new TaxiChofer();
        assertEquals("Beto, tel. 9511234567, licencia sin capturar", Flota.describir(u, f));

        f.licencia = "OAX-1";
        f.licenciaVence = LocalDate.of(2027, 3, 1);
        f.notas = "Turno de tarde";
        u.activo = false;
        assertEquals("Beto, tel. 9511234567, licencia OAX-1 vence 2027-03-01, notas: Turno de tarde, sin acceso",
                Flota.describir(u, f));
    }

    @Test
    void laContrasenaNuevaSeDictaFacilPorTelefono() {
        Set<String> vistas = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            String c = Flota.contrasenaNueva();
            // Tres grupos de 4, sin letras ni números que se confunden al dictarlos (i, l, o, 0, 1).
            assertTrue(c.matches("[a-hj-km-np-z2-9]{4}-[a-hj-km-np-z2-9]{4}-[a-hj-km-np-z2-9]{4}"), c);
            vistas.add(c);
        }
        assertEquals(200, vistas.size(), "no deben repetirse");
    }

    @Test
    void limpioQuitaEspaciosYDejaNullLoVacio() {
        assertNull(Flota.limpio(null));
        assertNull(Flota.limpio("   "));
        assertEquals("Tsuru", Flota.limpio("  Tsuru "));
    }
}
