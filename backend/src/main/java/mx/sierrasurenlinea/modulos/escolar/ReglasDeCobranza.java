package mx.sierrasurenlinea.modulos.escolar;

import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/** Cuentas de la cobranza, sin base de datos: periodos, becas, recargos y cómo se reparte un pago. */
final class ReglasDeCobranza {

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);
    private static final List<String> MESES = List.of("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio",
            "agosto", "septiembre", "octubre", "noviembre", "diciembre");

    private ReglasDeCobranza() {
    }

    /** "2026-09" → septiembre de 2026. */
    static YearMonth periodo(String periodo) {
        try {
            return YearMonth.parse(periodo == null ? "" : periodo.trim());
        } catch (DateTimeParseException e) {
            throw Errores.de(Status.BAD_REQUEST, "El periodo va como año-mes, por ejemplo 2026-09.");
        }
    }

    /** "septiembre 2026". */
    static String mes(YearMonth p) {
        return MESES.get(p.getMonthValue() - 1) + " " + p.getYear();
    }

    static LocalDate vencimiento(YearMonth p, int diaLimite) {
        return p.atDay(diaLimite);
    }

    /** Pesos con dos decimales. */
    static BigDecimal pesos(BigDecimal x) {
        return x.setScale(2, RoundingMode.HALF_UP);
    }

    /** Descuento de una beca sobre el monto (100 % = todo). */
    static BigDecimal descuento(BigDecimal monto, BigDecimal porcentaje) {
        if (porcentaje == null || porcentaje.signum() <= 0) {
            return pesos(BigDecimal.ZERO);
        }
        return pesos(monto.multiply(porcentaje.min(CIEN)).divide(CIEN, 4, RoundingMode.HALF_UP));
    }

    /** Recargo por pagar tarde: monto fijo + porcentaje de lo que se debe. Sin saldo, sin recargo. */
    static BigDecimal recargo(BigDecimal fijo, BigDecimal porcentaje, BigDecimal saldo) {
        if (saldo.signum() <= 0) {
            return pesos(BigDecimal.ZERO);
        }
        return pesos(fijo.add(saldo.multiply(porcentaje).divide(CIEN, 4, RoundingMode.HALF_UP)));
    }

    /**
     * Reparte un pago entre saldos, del primero al último: cada uno se cubre completo antes de pasar
     * al siguiente. Devuelve cuánto va a cada saldo (0 a los que no alcanzó). No se acepta pagar de más.
     */
    static List<BigDecimal> repartir(BigDecimal pago, List<BigDecimal> saldos) {
        BigDecimal total = saldos.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (pago.signum() <= 0) {
            throw Errores.de(Status.BAD_REQUEST, "El pago debe ser mayor que cero.");
        }
        if (pago.compareTo(total) > 0) {
            throw Errores.de(Status.CONFLICT, "El pago ($" + pesos(pago) + ") es mayor que lo que se debe ($"
                    + pesos(total) + ").");
        }
        List<BigDecimal> partes = new ArrayList<>();
        BigDecimal resta = pago;
        for (BigDecimal s : saldos) {
            BigDecimal parte = resta.min(s);
            partes.add(pesos(parte));
            resta = resta.subtract(parte);
        }
        return partes;
    }

    /** Como {@link #repartir}, pero sin rechazar lo que sobra: lo que no cabe en los saldos queda fuera. */
    static List<BigDecimal> repartirHasta(BigDecimal pago, List<BigDecimal> saldos) {
        List<BigDecimal> partes = new ArrayList<>();
        BigDecimal resta = pago.max(BigDecimal.ZERO);
        for (BigDecimal s : saldos) {
            BigDecimal parte = resta.min(s.max(BigDecimal.ZERO));
            partes.add(pesos(parte));
            resta = resta.subtract(parte);
        }
        return partes;
    }
}
