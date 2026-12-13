package mx.sierrasurenlinea.modulos.escolar;

import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Valida la CURP de un alumno: formato de RENAPO, fecha real y dígito verificador. La factura de
 * colegiatura (complemento IEDU) la exige, y una CURP mal capturada deja al padre sin deducción.
 */
public final class Curp {

    private static final Pattern FORMATO = Pattern.compile(
            "[A-Z][AEIOUX][A-Z]{2}\\d{6}[HMX]"
                    + "(AS|BC|BS|CC|CL|CM|CS|CH|DF|DG|GT|GR|HG|JC|MC|MN|MS|NT|NL|OC|PL|QT|QR|SP|SL|SR|TC|TS|TL|VZ|YN|ZS|NE)"
                    + "[B-DF-HJ-NP-TV-Z]{3}[0-9A-Z]\\d");

    private static final String VALORES = "0123456789ABCDEFGHIJKLMNÑOPQRSTUVWXYZ";

    private Curp() {
    }

    /** La CURP en mayúsculas y sin espacios, si es válida; si no, un 400 que dice qué falló. */
    public static String validar(String capturada) {
        String c = capturada == null ? "" : capturada.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        if (c.length() != 18) {
            throw Errores.de(Status.BAD_REQUEST, "La CURP debe tener 18 caracteres.");
        }
        if (!FORMATO.matcher(c).matches()) {
            throw Errores.de(Status.BAD_REQUEST, "La CURP " + c + " no tiene un formato válido.");
        }
        fechaDeNacimiento(c);
        if (Character.getNumericValue(c.charAt(17)) != digitoVerificador(c)) {
            throw Errores.de(Status.BAD_REQUEST, "La CURP " + c + " no es válida: revisa que esté bien escrita.");
        }
        return c;
    }

    /** Fecha de nacimiento que trae la CURP (el carácter 17 dice el siglo: dígito 1900, letra 2000). */
    public static LocalDate fechaDeNacimiento(String curp) {
        int siglo = Character.isDigit(curp.charAt(16)) ? 1900 : 2000;
        try {
            return LocalDate.of(siglo + Integer.parseInt(curp.substring(4, 6)),
                    Integer.parseInt(curp.substring(6, 8)), Integer.parseInt(curp.substring(8, 10)));
        } catch (DateTimeException e) {
            throw Errores.de(Status.BAD_REQUEST, "La fecha de la CURP " + curp + " no existe.");
        }
    }

    static int digitoVerificador(String curp) {
        int suma = 0;
        for (int i = 0; i < 17; i++) {
            suma += VALORES.indexOf(curp.charAt(i)) * (18 - i);
        }
        return (10 - suma % 10) % 10;
    }
}
