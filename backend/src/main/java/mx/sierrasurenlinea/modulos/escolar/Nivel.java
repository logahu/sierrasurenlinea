package mx.sierrasurenlinea.modulos.escolar;

import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;

import java.util.Locale;

/** Niveles educativos que puede impartir una escuela particular, con cuántos grados tiene cada uno. */
public enum Nivel {
    PREESCOLAR("Preescolar", 3),
    PRIMARIA("Primaria", 6),
    SECUNDARIA("Secundaria", 3),
    PROFESIONAL_TECNICO("Profesional técnico", 6),
    BACHILLERATO("Bachillerato", 6);

    public final String nombre;
    /** Grados (o semestres) del nivel: 1.º a este número. */
    public final int grados;

    Nivel(String nombre, int grados) {
        this.nombre = nombre;
        this.grados = grados;
    }

    public static Nivel de(String nivel) {
        try {
            return valueOf(nivel == null ? "" : nivel.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw Errores.de(Status.BAD_REQUEST,
                    "El nivel debe ser PREESCOLAR, PRIMARIA, SECUNDARIA, PROFESIONAL_TECNICO o BACHILLERATO.");
        }
    }

    /** Falla si el grado no existe en este nivel (por ejemplo, 4.º de secundaria). */
    public void validarGrado(int grado) {
        if (grado < 1 || grado > grados) {
            throw Errores.de(Status.BAD_REQUEST, nombre + " tiene grados del 1 al " + grados + ".");
        }
    }
}
