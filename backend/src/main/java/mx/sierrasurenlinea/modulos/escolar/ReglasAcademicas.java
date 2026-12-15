package mx.sierrasurenlinea.modulos.escolar;

import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Objects;

/** Reglas de calificación, sin base de datos: escala, decimales y promedios como en la boleta de la SEP. */
final class ReglasAcademicas {

    static final BigDecimal MINIMA = new BigDecimal("5");
    static final BigDecimal MAXIMA = new BigDecimal("10");
    /** Menos de 6 es reprobatoria. */
    static final BigDecimal APROBATORIA = new BigDecimal("6");

    private ReglasAcademicas() {
    }

    /** Una calificación capturada: de 5 a 10 con un decimal (8.25 no se acepta). */
    static BigDecimal valor(BigDecimal capturada) {
        if (capturada == null) {
            return null;
        }
        if (capturada.compareTo(MINIMA) < 0 || capturada.compareTo(MAXIMA) > 0) {
            throw Errores.de(Status.BAD_REQUEST, "Las calificaciones van de 5 a 10.");
        }
        if (capturada.stripTrailingZeros().scale() > 1) {
            throw Errores.de(Status.BAD_REQUEST, "Las calificaciones llevan a lo más un decimal (8.5).");
        }
        return capturada.setScale(1, RoundingMode.UNNECESSARY);
    }

    /** Promedio truncado a un decimal (8.96 → 8.9), sin contar lo que no se ha capturado. Sin nada: null. */
    static BigDecimal promedio(List<BigDecimal> valores) {
        List<BigDecimal> hay = valores.stream().filter(Objects::nonNull).toList();
        if (hay.isEmpty()) {
            return null;
        }
        BigDecimal suma = hay.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return suma.divide(BigDecimal.valueOf(hay.size()), 1, RoundingMode.DOWN);
    }

    static boolean reprobada(BigDecimal valor) {
        return valor != null && valor.compareTo(APROBATORIA) < 0;
    }
}
