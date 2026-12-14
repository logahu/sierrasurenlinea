package mx.sierrasurenlinea.modulos.escolar;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lector de CSV sencillo para lo que exporta Excel o Google Sheets: separador coma o punto y coma
 * (se decide por el encabezado), comillas dobles con "" adentro, saltos de línea dentro de comillas
 * y la marca BOM al inicio.
 */
final class Csv {

    private Csv() {
    }

    /** Todos los renglones, sin los que vienen vacíos. */
    static List<List<String>> leer(String texto) {
        String t = texto == null ? "" : texto.replace("﻿", "");
        char sep = separador(t);
        List<List<String>> renglones = new ArrayList<>();
        List<String> actual = new ArrayList<>();
        StringBuilder campo = new StringBuilder();
        boolean comillas = false;
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (comillas) {
                if (c == '"' && i + 1 < t.length() && t.charAt(i + 1) == '"') {
                    campo.append('"');
                    i++;
                } else if (c == '"') {
                    comillas = false;
                } else {
                    campo.append(c);
                }
            } else if (c == '"') {
                comillas = true;
            } else if (c == sep) {
                actual.add(campo.toString().trim());
                campo.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < t.length() && t.charAt(i + 1) == '\n') {
                    i++;
                }
                cerrar(renglones, actual, campo);
                actual = new ArrayList<>();
            } else {
                campo.append(c);
            }
        }
        cerrar(renglones, actual, campo);
        return renglones;
    }

    private static void cerrar(List<List<String>> renglones, List<String> actual, StringBuilder campo) {
        actual.add(campo.toString().trim());
        campo.setLength(0);
        if (actual.stream().anyMatch(s -> !s.isEmpty())) {
            renglones.add(actual);
        }
    }

    private static char separador(String t) {
        int fin = t.indexOf('\n');
        String primera = fin < 0 ? t : t.substring(0, fin);
        long comas = primera.chars().filter(c -> c == ',').count();
        long puntoYComa = primera.chars().filter(c -> c == ';').count();
        return puntoYComa > comas ? ';' : ',';
    }

    /** "Apellido Paterno" → "apellido_paterno", sin acentos. */
    static String columna(String encabezado) {
        return Normalizer.normalize(encabezado, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).trim().replaceAll("[^a-z0-9]+", "_").replaceAll("(^_+|_+$)", "");
    }
}
