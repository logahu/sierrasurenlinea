package mx.sierrasurenlinea.modulos.escolar;

import jakarta.ws.rs.WebApplicationException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pruebas unitarias (sin Quarkus ni base de datos) de {@link Curp} y {@link Nivel}. */
class CurpTest {

    /** CURP de ejemplo con dígito verificador correcto: nacida el 12/jun/2015 en Oaxaca. */
    private static final String VALIDA = "LOSE150612MOCPNSA8";

    @Test
    void aceptaUnaCurpValidaAunqueVengaEnMinusculasYConEspacios() {
        assertEquals(VALIDA, Curp.validar(" lose150612 mocpnsa8 "));
        assertEquals("GOLH850312HOCNPG08", Curp.validar("GOLH850312HOCNPG08"));
    }

    @Test
    void rechazaLargoFormatoYDigitoVerificador() {
        assertEquals(400, assertThrows(WebApplicationException.class, () -> Curp.validar("LOSE150612")).getResponse().getStatus());
        assertThrows(WebApplicationException.class, () -> Curp.validar("LOSE150612MXXPNSA8"), "estado que no existe");
        assertThrows(WebApplicationException.class, () -> Curp.validar("LOSE150612MOCPNSA7"), "dígito verificador");
        assertThrows(WebApplicationException.class, () -> Curp.validar("LOSE151312MOCPNSA8"), "mes 13");
    }

    @Test
    void laFechaDeNacimientoSaleDeLaCurpConSuSiglo() {
        assertEquals(LocalDate.of(2015, 6, 12), Curp.fechaDeNacimiento(VALIDA));
        assertEquals(LocalDate.of(1985, 3, 12), Curp.fechaDeNacimiento("GOLH850312HOCNPG08"));
        assertEquals(LocalDate.of(2020, 2, 29), Curp.fechaDeNacimiento(Curp.validar("PEXJ200229HOCRXNA6")));
    }

    @Test
    void laFechaCapturadaDebeCoincidirConLaDeLaCurp() {
        assertEquals(LocalDate.of(2015, 6, 12), ControlDeAlumnos.fechaNacimiento(VALIDA, null));
        assertEquals(LocalDate.of(2015, 6, 12), ControlDeAlumnos.fechaNacimiento(VALIDA, LocalDate.of(2015, 6, 12)));
        WebApplicationException e = assertThrows(WebApplicationException.class,
                () -> ControlDeAlumnos.fechaNacimiento(VALIDA, LocalDate.of(2015, 6, 13)));
        assertTrue(e.getResponse().getEntity().toString().contains("2015-06-12"));
    }

    @Test
    void cadaNivelTieneSusGrados() {
        assertEquals(Nivel.PRIMARIA, Nivel.de(" primaria "));
        Nivel.PRIMARIA.validarGrado(6);
        assertThrows(WebApplicationException.class, () -> Nivel.SECUNDARIA.validarGrado(4));
        assertThrows(WebApplicationException.class, () -> Nivel.PREESCOLAR.validarGrado(0));
        assertThrows(WebApplicationException.class, () -> Nivel.de("universidad"));
    }

    @Test
    void parentescoYNombresSeGuardanLimpios() {
        assertEquals("MADRE", ControlDeAlumnos.parentesco(" madre "));
        assertThrows(WebApplicationException.class, () -> ControlDeAlumnos.parentesco("abuela"));
        assertEquals("Ana María", ControlDeAlumnos.texto("  Ana   María "));
        assertEquals("A", ConfiguracionEscolar.nombreGrupo(" a "));
        assertEquals(null, ConfiguracionEscolar.clave("  "));
    }
}
