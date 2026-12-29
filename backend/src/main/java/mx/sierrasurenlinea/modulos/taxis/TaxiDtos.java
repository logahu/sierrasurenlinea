package mx.sierrasurenlinea.modulos.taxis;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Lo que entra y sale del panel de taxis, del chofer y del pasajero (antes vivía dentro de los
 * Resources). Los nombres de los campos son el JSON que usa el frontend: no cambiarlos.
 */
public final class TaxiDtos {

    private TaxiDtos() {
    }

    // ------------------------------------------------------------------ Salida

    public record Resumen(String slug, String nombre, String color, String turnoInicio, String turnoFin,
                          LocalDate hoy, boolean enTurno, boolean esPresidente, long unidades, long choferes,
                          long conChoferHoy, List<UnidadHoy> unidadesHoy, boolean mapaPasajero,
                          boolean rolTurnos, int rolSegundos, Nocturno nocturno, boolean invitados,
                          boolean rutaBase, boolean veRuta) {
    }

    /** Recargo nocturno del sitio: pesos por viaje (0 = no cobra) y su horario. */
    public record Nocturno(BigDecimal monto, String inicio, String fin) {
        static Nocturno de(TaxiSitio t) {
            TaxiSitio s = t == null ? new TaxiSitio() : t;
            return new Nocturno(s.nocturnoMonto, s.nocturnoInicio.toString(), s.nocturnoFin.toString());
        }
    }

    /** {@code avatar}: su foto (la que verá el pasajero), un dibujo («avatar:…») o vacío. */
    public record ChoferBreve(Long id, String nombre, String telefono, String avatar) {
        public static ChoferBreve de(Usuario u) {
            return u == null ? null : new ChoferBreve(u.id, u.nombre, u.telefono, u.avatar);
        }
    }

    public record UnidadDto(Long id, String numero, String placas, String modelo, String color, boolean activa,
                            ChoferBreve titular) {
        public static UnidadDto de(TaxiUnidad u) {
            return new UnidadDto(u.id, u.numero, u.placas, u.modelo, u.color, u.activa, ChoferBreve.de(u.titular));
        }

        /** Para el pasajero: sin el titular (puede no ser quien maneja, y llevaría su teléfono). */
        static UnidadDto paraPasajero(TaxiUnidad u) {
            return new UnidadDto(u.id, u.numero, u.placas, u.modelo, u.color, u.activa, null);
        }
    }

    /** Una unidad hoy: el chofer asignado o, si nadie lo ha confirmado, el titular sugerido. */
    public record UnidadHoy(UnidadDto unidad, ChoferBreve chofer, boolean confirmado, String asignadoPor,
                            Instant actualizado) {
    }

    public record ChoferDto(Long id, String nombre, String telefono, boolean activo, String licencia,
                            LocalDate licenciaVence, boolean licenciaVencida, String notas, String unidadTitular,
                            String unidadHoy, boolean dePrueba, String avatar) {
    }

    /** Alta de chofer: la contraseña solo se ve en esta respuesta. */
    public record ChoferNuevo(ChoferDto chofer, String contrasena) {
    }

    /** Un renglón del pase de lista: la unidad (si tiene hoy), su chofer y cómo va su día. */
    public record FilaLista(UnidadDto unidad, ChoferBreve chofer, boolean confirmado, Asistencia.EstadoDia dia,
                            List<String> acciones, String enViaje) {
    }

    /** Viajes del sitio: los que están en curso y los que terminaron o se cancelaron hoy. */
    public record ViajesSitio(List<Viajes.ViajeDto> activos, List<Viajes.ViajeDto> programados,
                              List<Viajes.ViajeDto> deHoy, RolDto rol, List<Sos.Alerta> sos) {
    }

    /** El rol de turnos del sitio; apagado, la fila va vacía. {@code segundos}: para contestar un viaje. */
    public record RolDto(boolean activo, int segundos, List<LugarDto> fila) {
    }

    /** Un lugar del rol. {@code ofrecido}: folio del viaje que está contestando y los segundos que le quedan. */
    public record LugarDto(int lugar, ChoferBreve chofer, String unidad, Instant desde, String ofrecido, Integer restan) {
    }

    /**
     * El rol para el chofer: su lugar (null si no está en la fila) entre {@code total} y, si le toca, el
     * viaje que se le ofrece y los segundos que le quedan para contestar.
     */
    public record MiRol(boolean activo, int segundos, Integer lugar, int total, Long ofrecido, Integer restan) {
    }

    /**
     * Un taxi en el mapa de la base. {@code estado}: el del pase de lista; {@code enViaje}: folio si trae
     * uno; {@code vigente}: la ubicación es de los últimos 3 min (si no, se pinta en gris).
     */
    public record TaxiMapa(ChoferBreve chofer, String unidad, String estado, String enViaje, BigDecimal lat,
                           BigDecimal lng, Integer rumbo, Instant actualizado, boolean vigente) {
    }

    /** Cuántos taxis libres hay y cuánto tardaría el más cercano (para el pasajero). */
    public record Espera(int libres, Integer minutos, Double distanciaKm) {
    }

    // ------------------------------------------------------------------ Entrada

    public record EdicionTurno(
            @NotBlank @Pattern(regexp = "\\d{2}:\\d{2}", message = "Hora como 06:00.") String inicio,
            @NotBlank @Pattern(regexp = "\\d{2}:\\d{2}", message = "Hora como 22:00.") String fin) {
    }

    public record EdicionUnidad(
            @NotBlank(message = "Escribe el número económico.") @Size(max = 10, message = "Máximo 10 caracteres.") String numero,
            @Size(max = 12, message = "Máximo 12 caracteres.") String placas,
            @Size(max = 60) String modelo,
            @Size(max = 30) String color,
            Long titularId,
            boolean activa) {
    }

    public record EdicionChofer(
            @NotBlank(message = "Escribe el nombre.") @Size(max = 80) String nombre,
            @NotBlank(message = "Escribe el teléfono.") String telefono,
            @Size(max = 30) String licencia,
            LocalDate licenciaVence,
            @Size(max = 300) String notas,
            Boolean activo) {
    }

    public record EdicionNocturno(
            @NotNull(message = "Escribe el recargo.") @DecimalMin(value = "0", message = "El recargo no puede ser negativo.")
            @DecimalMax(value = "500", message = "El recargo va de $0 a $500.") BigDecimal monto,
            @NotBlank @Pattern(regexp = "\\d{2}:\\d{2}", message = "Hora como 22:00.") String inicio,
            @NotBlank @Pattern(regexp = "\\d{2}:\\d{2}", message = "Hora como 06:00.") String fin) {
    }

    public record EdicionRol(boolean activo, int segundos) {
    }

    public record CambioDeLugar(int lugar) {
    }

    public record AsignacionHoy(Long choferId) {
    }

    public record Reserva(Long choferId) {
    }

    public record MovimientoNuevo(
            @NotBlank(message = "Falta el movimiento.") String tipo,
            @Size(max = 200, message = "El motivo es muy largo (máximo 200).") String motivo) {
    }

    public record SolicitudFoto(String tipo, Long bytes) {
    }

    public record EdicionFoto(@Size(max = 500) String avatar) {
    }

    public record EdicionInvitados(boolean activo) {
    }

    public record EdicionRutaBase(boolean activo) {
    }

    public record EdicionMapaPasajero(boolean activo) {
    }
}
