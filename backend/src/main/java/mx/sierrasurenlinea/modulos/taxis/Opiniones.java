package mx.sierrasurenlinea.modulos.taxis;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Lo que opina el pasajero: calificación del viaje (con o sin cuenta) y quejas o sugerencias con folio
 * (con cuenta). Las ven el administrador y el presidente del sitio; la base no, porque la queja puede ser
 * de ella, y el chofer solo ve su promedio, nunca quién opinó. Corre en la transacción de quien llama.
 */
@ApplicationScoped
public class Opiniones {

    /** Hasta cuándo se puede calificar un viaje terminado. */
    static final Duration PLAZO = Duration.ofDays(7);
    /** Con menos calificaciones no se muestra el promedio: una sola diría quién la puso. */
    static final int MINIMO_PARA_PROMEDIO = 3;
    static final int QUEJAS_AL_DIA = 5;
    private static final int RECIENTES = 200;

    @Inject
    Event<Viajes.Aviso> avisos;

    public record NuevaCalificacion(
            @NotNull(message = "Elige de 1 a 5 estrellas.") @Min(value = 1, message = "Elige de 1 a 5 estrellas.")
            @Max(value = 5, message = "Elige de 1 a 5 estrellas.") Integer estrellas,
            @Size(max = 300, message = "Máximo 300 letras.") String comentario) {
    }

    public record NuevaQueja(String tipo, String asunto,
                             @NotBlank(message = "Cuéntanos qué pasó.") @Size(max = 1000, message = "Máximo 1000 letras.") String texto,
                             Long viajeId) {
    }

    public record RespuestaQueja(@NotBlank String estado, @Size(max = 500, message = "Máximo 500 letras.") String respuesta) {
    }

    public record Promedio(double promedio, long total) {
    }

    /** {@code pasajero}: solo para el panel; {@code nombreChofer}: el del viaje, si la queja es de un viaje. */
    public record QuejaDto(Long id, String folio, String sitio, String tipo, String asunto, String texto, String estado,
                           String respuesta, String respondio, String viaje, String nombreChofer,
                           Viajes.PasajeroDto pasajero, boolean prueba, Instant creado, Instant actualizado) {
    }

    public record PromedioChofer(TaxiDtos.ChoferBreve chofer, double promedio, long total) {
    }

    public record CalificacionDto(Long id, String viaje, String nombreChofer, int estrellas, String comentario, Instant creado,
                                  boolean prueba) {
    }

    public record Resumen(Promedio sitio, List<PromedioChofer> choferes, List<CalificacionDto> recientes) {
    }

    // ------------------------------------------------------------------ Calificar

    /** Una vez por viaje; {@code v} ya viene bloqueado y revisado (es de quien califica). */
    public void calificar(Viaje v, NuevaCalificacion c) {
        if (!Viaje.TERMINADO.equals(v.estado) || v.chofer == null) {
            throw Errores.de(Status.CONFLICT, "Podrás calificar cuando termine el viaje.");
        }
        if (v.terminado.isBefore(Instant.now().minus(PLAZO))) {
            throw Errores.de(Status.CONFLICT, "Ya pasó el tiempo para calificar este viaje (7 días).");
        }
        if (CalificacionViaje.findById(v.id) != null) {
            throw Errores.de(Status.CONFLICT, "Ya calificaste este viaje.");
        }
        CalificacionViaje x = new CalificacionViaje();
        x.viaje = v;
        x.negocio = v.negocio;
        x.chofer = v.chofer;
        x.estrellas = c.estrellas();
        x.comentario = Viajes.limpio(c.comentario());
        x.persist();
    }

    /** El último viaje de la cuenta que terminó hace menos de 7 días y no ha calificado. */
    public static Optional<Viaje> porCalificar(Cliente c) {
        return Viaje.<Viaje>find("pedido.cliente = ?1 and estado = ?2 and terminado > ?3 order by terminado desc", c,
                        Viaje.TERMINADO, Instant.now().minus(PLAZO)).firstResultOptional()
                .filter(v -> CalificacionViaje.findById(v.id) == null);
    }

    static Integer estrellasDe(Viaje v) {
        CalificacionViaje c = Viaje.TERMINADO.equals(v.estado) ? CalificacionViaje.findById(v.id) : null;
        return c == null ? null : c.estrellas;
    }

    /** El promedio del chofer, o null si tiene pocas calificaciones. Las de prueba no cuentan. */
    static Promedio delChofer(Usuario chofer) {
        return CalificacionViaje.getEntityManager().createQuery("select avg(c.estrellas), count(c) from CalificacionViaje c"
                        + " where c.chofer = :x and c.viaje.pedido.prueba = false", Object[].class)
                .setParameter("x", chofer).getResultStream().findFirst().map(Opiniones::promedio)
                .filter(p -> p.total() >= MINIMO_PARA_PROMEDIO).orElse(null);
    }

    public Resumen resumen(Negocio n, Usuario quien) {
        soloPresidente(quien);
        var em = CalificacionViaje.getEntityManager();
        Promedio sitio = promedio(em.createQuery("select avg(c.estrellas), count(c) from CalificacionViaje c"
                + " where c.negocio = :n and c.viaje.pedido.prueba = false", Object[].class).setParameter("n", n).getSingleResult());
        List<PromedioChofer> choferes = em.createQuery("select c.chofer, avg(c.estrellas), count(c) from CalificacionViaje c"
                        + " where c.negocio = :n and c.viaje.pedido.prueba = false group by c.chofer", Object[].class)
                .setParameter("n", n).getResultStream()
                .map(r -> new PromedioChofer(TaxiDtos.ChoferBreve.de((Usuario) r[0]), redondo((Number) r[1]), ((Number) r[2]).longValue()))
                .sorted(java.util.Comparator.comparingDouble(PromedioChofer::promedio)
                        .thenComparing(p -> p.chofer().nombre())).toList();
        List<CalificacionDto> recientes = CalificacionViaje.<CalificacionViaje>find("negocio = ?1 order by creado desc", n)
                .page(0, RECIENTES).list().stream()
                .map(c -> new CalificacionDto(c.id, c.viaje.pedido.folio, c.chofer.nombre, c.estrellas, c.comentario, c.creado,
                        c.viaje.pedido.prueba)).toList();
        return new Resumen(sitio, choferes, recientes);
    }

    private static Promedio promedio(Object[] r) {
        return new Promedio(redondo((Number) r[0]), ((Number) r[1]).longValue());
    }

    private static double redondo(Number n) {
        return n == null ? 0 : Math.round(n.doubleValue() * 10) / 10.0;
    }

    // ------------------------------------------------------------------ Quejas

    /** {@code v}: el viaje del que se queja (ya revisado que es suyo) o null. */
    public QuejaDto levantar(Cliente c, Negocio n, NuevaQueja q, Viaje v) {
        if (!n.tieneModulo(Modulo.TAXIS)) {
            throw Errores.de(Status.NOT_FOUND, n.nombre + " no es un sitio de taxis.");
        }
        if (!QuejaTaxi.TIPOS.contains(q.tipo()) || !QuejaTaxi.ASUNTOS.contains(q.asunto())) {
            throw Errores.de(Status.BAD_REQUEST, "Elige si es queja o sugerencia y de qué trata.");
        }
        if (v != null && !v.negocio.id.equals(n.id)) {
            throw Errores.de(Status.BAD_REQUEST, "Ese viaje es de otro sitio.");
        }
        if (QuejaTaxi.count("cliente = ?1 and creado > ?2", c, Instant.now().minus(Duration.ofDays(1))) >= QUEJAS_AL_DIA) {
            throw Errores.de(429, "Ya mandaste " + QUEJAS_AL_DIA + " hoy. El sitio las está revisando.");
        }
        QuejaTaxi x = new QuejaTaxi();
        x.negocio = n;
        x.cliente = c;
        x.viaje = v;
        x.chofer = v == null ? null : v.chofer;
        x.tipo = q.tipo();
        x.asunto = q.asunto();
        x.texto = q.texto().trim();
        x.prueba = c.probador;
        x.persistAndFlush();
        String que = x.tipo.equals("QUEJA") ? "la queja " : "la sugerencia ";
        Bitacora.anotar(c, n, "QUEJA", x.id, "Mandó " + que + x.folio(), v == null ? null : "Viaje " + v.pedido.folio);
        Usuario.<Usuario>list("activo = true and (rol = ?1 or (rol = ?2 and negocio = ?3))", Rol.DUENO, Rol.ENCARGADO, n)
                .forEach(u -> avisos.fire(new Viajes.Aviso(u.id, null, (x.prueba ? "🧪 PRUEBA · " : "") + n.nombre + ": "
                        + x.tipo.toLowerCase() + " " + x.folio(), "Ábrela en Mi sitio › Quejas para darle respuesta.",
                        "queja-" + x.id, "/admin/negocios/" + n.slug + "/taxis")));
        return dto(x, false);
    }

    public static List<QuejaDto> mias(Cliente c) {
        return QuejaTaxi.<QuejaTaxi>list("cliente = ?1 order by creado desc", c).stream().map(q -> dto(q, false)).toList();
    }

    /** Primero las que faltan de resolver, de la más vieja a la más nueva; luego las resueltas recientes. */
    public List<QuejaDto> delSitio(Negocio n, Usuario quien) {
        soloPresidente(quien);
        List<QuejaTaxi> todas = new java.util.ArrayList<>(QuejaTaxi.<QuejaTaxi>list("negocio = ?1 and estado <> ?2 order by creado",
                n, QuejaTaxi.RESUELTA));
        todas.addAll(QuejaTaxi.<QuejaTaxi>find("negocio = ?1 and estado = ?2 order by actualizado desc", n, QuejaTaxi.RESUELTA)
                .page(0, RECIENTES).list());
        return todas.stream().map(q -> dto(q, true)).toList();
    }

    /** El presidente la marca en revisión o resuelta; para resolverla debe contestar. Se avisa al pasajero. */
    public List<QuejaDto> responder(Negocio n, Long id, RespuestaQueja r, Usuario quien) {
        soloPresidente(quien);
        QuejaTaxi q = QuejaTaxi.findById(id);
        if (q == null || !q.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe esa queja.");
        }
        if (!List.of(QuejaTaxi.EN_REVISION, QuejaTaxi.RESUELTA).contains(r.estado())) {
            throw Errores.de(Status.BAD_REQUEST, "Elige «En revisión» o «Resuelta».");
        }
        String respuesta = Viajes.limpio(r.respuesta());
        if (QuejaTaxi.RESUELTA.equals(r.estado()) && respuesta == null) {
            throw Errores.de(Status.BAD_REQUEST, "Escribe la respuesta para el pasajero antes de resolverla.");
        }
        String antes = q.estado;
        boolean cambio = !antes.equals(r.estado()) || !java.util.Objects.equals(q.respuesta, respuesta);
        if (cambio) {
            q.estado = r.estado();
            q.respuesta = respuesta;
            q.respondio = quien;
            q.actualizado = Instant.now();
            Bitacora.anotar(quien, n, "QUEJA", q.id, "Atendió " + q.folio(), antes + " → " + q.estado);
            if (q.cliente != null) {
                avisos.fire(new Viajes.Aviso(null, q.cliente.id, n.nombre + ": tu " + q.tipo.toLowerCase() + " " + q.folio(),
                        QuejaTaxi.RESUELTA.equals(q.estado) ? "Ya tiene respuesta." : "La están revisando.", "queja-" + q.id, "/" + n.slug));
            }
        }
        return delSitio(n, quien);
    }

    static QuejaDto dto(QuejaTaxi q, boolean paraPanel) {
        return new QuejaDto(q.id, q.folio(), q.negocio.nombre, q.tipo, q.asunto, q.texto, q.estado, q.respuesta,
                paraPanel && q.respondio != null ? q.respondio.nombre : null, q.viaje == null ? null : q.viaje.pedido.folio,
                q.chofer == null ? null : q.chofer.nombre,
                paraPanel && q.cliente != null ? new Viajes.PasajeroDto(q.cliente.nombre, q.cliente.telefono) : null,
                q.prueba, q.creado, q.actualizado);
    }

    private static void soloPresidente(Usuario u) {
        if (!u.esDueno() && !Rol.ENCARGADO.equals(u.rol)) {
            throw Errores.de(Status.FORBIDDEN, "Las quejas y calificaciones las ve el presidente del sitio.");
        }
    }
}
