package mx.sierrasurenlinea.modulos.escolar;

import jakarta.ws.rs.WebApplicationException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Pruebas unitarias del lector de CSV y de las columnas de la importación de alumnos. */
class CsvTest {

    @Test
    void leeComasComillasYRenglonesVacios() {
        List<List<String>> r = Csv.leer("nombre,apellido\r\n\"Pérez, Ana\",\"dice \"\"hola\"\"\"\n\n,\nJuan,López");
        assertEquals(List.of(List.of("nombre", "apellido"), List.of("Pérez, Ana", "dice \"hola\""),
                List.of("Juan", "López")), r);
    }

    @Test
    void reconocePuntoYComaDeExcelEnEspanolYLaMarcaBom() {
        List<List<String>> r = Csv.leer("﻿Nombre;Apellido Paterno;CURP\nAna;Pérez;X");
        assertEquals(List.of("Nombre", "Apellido Paterno", "CURP"), r.get(0));
        assertEquals(List.of("Ana", "Pérez", "X"), r.get(1));
    }

    @Test
    void lasColumnasSeNormalizan() {
        assertEquals("apellido_paterno", Csv.columna(" Apellido  Paterno "));
        assertEquals("tutor_telefono", Csv.columna("Tutor teléfono"));
        Map<String, Integer> m = ImportacionDeAlumnos.columnas(List.of("CURP", "Nombre", "Apellido paterno"));
        assertEquals(0, m.get("curp"));
        Map<String, String> v = ImportacionDeAlumnos.valores(m, List.of("abc", "Ana"));
        assertEquals("", v.get("apellido_paterno"), "columna corta");
        assertEquals("", v.get("grupo"), "columna ausente");
    }

    @Test
    void faltaUnaColumnaObligatoria() {
        WebApplicationException e = assertThrows(WebApplicationException.class,
                () -> ImportacionDeAlumnos.columnas(List.of("nombre", "curp")));
        assertTrue(ImportacionDeAlumnos.mensaje(e).contains("apellido_paterno"));
    }
}
