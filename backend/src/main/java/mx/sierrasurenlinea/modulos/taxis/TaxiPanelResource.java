package mx.sierrasurenlinea.modulos.taxis;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.seguridad.Contrasenas;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Panel de un sitio de taxis: turno, unidades, choferes y «chofer del día» (quién maneja cada unidad hoy).
 * Lo usan el administrador, el presidente del sitio (su encargado) y la base. Todo cambio queda en la
 * bitácora con el antes y el después.
 */
@Path("/api/admin/negocios/{slug}/taxis")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO, Rol.BASE})
public class TaxiPanelResource {

    static final String UNIDAD = "UNIDAD";
    static final String CHOFER = "CHOFER";
    static final String CHOFER_DIA = "CHOFER_DIA";
    static final String TURNO = "TURNO";

    private static final SecureRandom AZAR = new SecureRandom();
    private static final String LETRAS = "abcdefghjkmnpqrstuvwxyz23456789";

    @Inject
    SesionActual sesion;

    @Inject
    mx.sierrasurenlinea.plataforma.fotos.Avatares avatares;

    @Inject
    Viajes viajes;

    // ------------------------------------------------------------------ DTO

    public record Resumen(String slug, String nombre, String color, String turnoInicio, String turnoFin,
                          LocalDate hoy, boolean enTurno, boolean esPresidente, long unidades, long choferes,
                          long conChoferHoy, List<UnidadHoy> unidadesHoy, boolean mapaPasajero) {
    }

    /** {@code avatar}: su foto (la que verá el pasajero), un dibujo («avatar:…») o vacío. */
    public record ChoferBreve(Long id, String nombre, String telefono, String avatar) {
        static ChoferBreve de(Usuario u) {
            return u == null ? null : new ChoferBreve(u.id, u.nombre, u.telefono, u.avatar);
        }
    }

    public record UnidadDto(Long id, String numero, String placas, String modelo, String color, boolean activa,
                            ChoferBreve titular) {
        static UnidadDto de(TaxiUnidad u) {
            return new UnidadDto(u.id, u.numero, u.placas, u.modelo, u.color, u.activa, ChoferBreve.de(u.titular));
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

    /** Alta de chofer: la contraseña solo se ve en esta respuesta. */
    public record ChoferNuevo(ChoferDto chofer, String contrasena) {
    }

    public record AsignacionHoy(Long choferId) {
    }

    /** Un renglón del pase de lista: la unidad (si tiene hoy), su chofer y cómo va su día. */
    public record FilaLista(UnidadDto unidad, ChoferBreve chofer, boolean confirmado, Asistencia.EstadoDia dia,
                            List<String> acciones, String enViaje) {
    }

    /** Viajes del sitio: los que están en curso y los que terminaron o se cancelaron hoy. */
    public record ViajesSitio(List<Viajes.ViajeDto> activos, List<Viajes.ViajeDto> programados,
                              List<Viajes.ViajeDto> deHoy) {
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

    // ------------------------------------------------------------------ Acceso

    /** El sitio, si existe, es de taxis y quien entra es el administrador, su presidente o su base. */
    Negocio sitio(String slug) {
        Negocio n = Negocio.porSlug(slug).orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe el sitio " + slug + "."));
        if (!n.esTaxi()) {
            throw Errores.de(Status.NOT_FOUND, n.nombre + " no es un sitio de taxis.");
        }
        Usuario u = sesion.usuario();
        boolean suyo = u.negocio != null && u.negocio.id.equals(n.id);
        if (!u.esDueno() && !(suyo && (Rol.ENCARGADO.equals(u.rol) || Rol.BASE.equals(u.rol)))) {
            throw Errores.de(Status.FORBIDDEN, "Solo puedes ver tu sitio.");
        }
        return n;
    }

    static LocalDate hoy() {
        return LocalDate.now(mx.sierrasurenlinea.plataforma.comun.Hora.ZONA);
    }

    // ------------------------------------------------------------------ Resumen y turno

    @GET
    @Transactional
    public Resumen resumen(@PathParam("slug") String slug) {
        Negocio n = sitio(slug);
        TaxiSitio t = TaxiSitio.de(n);
        List<UnidadHoy> hoy = unidadesHoy(n);
        LocalTime ahora = LocalTime.now(mx.sierrasurenlinea.plataforma.comun.Hora.ZONA);
        boolean enTurno = !ahora.isBefore(t.turnoInicio) && ahora.isBefore(t.turnoFin);
        Usuario u = sesion.usuario();
        return new Resumen(n.slug, n.nombre, n.colorPrimario, t.turnoInicio.toString(), t.turnoFin.toString(), hoy(),
                enTurno, u.esDueno() || Rol.ENCARGADO.equals(u.rol),
                TaxiUnidad.count("negocio = ?1 and activa = true", n),
                Usuario.count("negocio = ?1 and rol = ?2 and activo = true", n, Rol.CHOFER),
                hoy.stream().filter(UnidadHoy::confirmado).count(), hoy, t.mapaPasajero);
    }

    /** El turno lo cambian el administrador y el presidente; la base no. */
    @PUT
    @Path("/turno")
    @Transactional
    public Resumen turno(@PathParam("slug") String slug, @Valid @NotNull EdicionTurno e) {
        Negocio n = sitio(slug);
        Usuario u = sesion.usuario();
        if (Rol.BASE.equals(u.rol)) {
            throw Errores.de(Status.FORBIDDEN, "El turno lo cambia el presidente del sitio.");
        }
        LocalTime inicio, fin;
        try {
            inicio = LocalTime.parse(e.inicio());
            fin = LocalTime.parse(e.fin());
        } catch (Exception ex) {
            throw Errores.de(Status.BAD_REQUEST, "Escribe las horas como 06:00 y 22:00.");
        }
        if (!fin.isAfter(inicio)) {
            throw Errores.de(Status.BAD_REQUEST, "El turno debe terminar después de empezar.");
        }
        TaxiSitio t = TaxiSitio.de(n);
        String antes = t.turnoInicio + "–" + t.turnoFin;
        t.turnoInicio = inicio;
        t.turnoFin = fin;
        t.actualizado = Instant.now();
        Bitacora.anotar(u, n, TURNO, n.id, "Cambió el turno del sitio", antes + " → " + inicio + "–" + fin);
        return resumen(slug);
    }

    // ------------------------------------------------------------------ Unidades

    @GET
    @Path("/unidades")
    @Transactional
    public List<UnidadDto> unidades(@PathParam("slug") String slug) {
        Negocio n = sitio(slug);
        return TaxiUnidad.<TaxiUnidad>list("negocio = ?1", n).stream()
                .sorted(TaxiPanelResource::porNumero).map(UnidadDto::de).toList();
    }

    @POST
    @Path("/unidades")
    @Transactional
    public Response crearUnidad(@PathParam("slug") String slug, @Valid @NotNull EdicionUnidad e) {
        Negocio n = sitio(slug);
        TaxiUnidad u = new TaxiUnidad();
        u.negocio = n;
        aplicar(n, u, e);
        u.persist();
        Bitacora.anotar(sesion.usuario(), n, UNIDAD, u.id, "Dio de alta la " + u.etiqueta(), describir(u));
        return Response.status(Status.CREATED).entity(UnidadDto.de(u)).build();
    }

    @PUT
    @Path("/unidades/{id}")
    @Transactional
    public UnidadDto editarUnidad(@PathParam("slug") String slug, @PathParam("id") Long id,
                                  @Valid @NotNull EdicionUnidad e) {
        Negocio n = sitio(slug);
        TaxiUnidad u = unidad(n, id);
        String antes = describir(u);
        aplicar(n, u, e);
        String despues = describir(u);
        if (!antes.equals(despues)) {
            Bitacora.anotar(sesion.usuario(), n, UNIDAD, u.id, "Editó la " + u.etiqueta(), antes + " → " + despues);
        }
        return UnidadDto.de(u);
    }

    private void aplicar(Negocio n, TaxiUnidad u, EdicionUnidad e) {
        String numero = e.numero().trim().toUpperCase();
        TaxiUnidad.<TaxiUnidad>find("negocio = ?1 and numero = ?2", n, numero).firstResultOptional()
                .filter(otra -> !otra.id.equals(u.id))
                .ifPresent(otra -> {
                    throw Errores.de(Status.CONFLICT, "Ya existe la unidad " + numero + ".");
                });
        u.numero = numero;
        u.placas = limpio(e.placas() == null ? null : e.placas().toUpperCase());
        u.modelo = limpio(e.modelo());
        u.color = limpio(e.color());
        u.titular = e.titularId() == null ? null : chofer(n, e.titularId());
        if (u.titular != null) {
            TaxiUnidad.<TaxiUnidad>find("negocio = ?1 and titular = ?2", n, u.titular).list().stream()
                    .filter(otra -> !otra.id.equals(u.id))
                    .findFirst()
                    .ifPresent(otra -> {
                        throw Errores.de(Status.CONFLICT, u.titular.nombre + " ya es titular de la unidad "
                                + otra.numero + ". Un chofer solo puede ser titular de una unidad.");
                    });
        }
        u.activa = e.activa();
    }

    private static String describir(TaxiUnidad u) {
        List<String> p = new ArrayList<>();
        p.add("número " + u.numero);
        if (u.placas != null) p.add("placas " + u.placas);
        if (u.modelo != null) p.add(u.modelo);
        if (u.color != null) p.add(u.color);
        p.add("titular " + (u.titular == null ? "sin asignar" : u.titular.nombre));
        if (!u.activa) p.add("fuera de servicio");
        return String.join(", ", p);
    }

    private static TaxiUnidad unidad(Negocio n, Long id) {
        TaxiUnidad u = TaxiUnidad.findById(id);
        if (u == null || !u.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe esa unidad.");
        }
        return u;
    }

    private static int porNumero(TaxiUnidad a, TaxiUnidad b) {
        try {
            return Integer.compare(Integer.parseInt(a.numero), Integer.parseInt(b.numero));
        } catch (NumberFormatException e) {
            return a.numero.compareTo(b.numero);
        }
    }

    // ------------------------------------------------------------------ Choferes

    @GET
    @Path("/choferes")
    @Transactional
    public List<ChoferDto> choferes(@PathParam("slug") String slug) {
        Negocio n = sitio(slug);
        return Usuario.<Usuario>list("negocio = ?1 and rol = ?2 order by activo desc, nombre", n, Rol.CHOFER)
                .stream().map(u -> choferDto(n, u)).toList();
    }

    /** Alta de chofer: crea su cuenta (entra con su teléfono) y su ficha. */
    @POST
    @Path("/choferes")
    @Transactional
    public Response crearChofer(@PathParam("slug") String slug, @Valid @NotNull EdicionChofer e) {
        Negocio n = sitio(slug);
        Usuario u = new Usuario();
        u.telefono = telefonoLibre(e.telefono(), null);
        u.nombre = e.nombre().trim();
        u.rol = Rol.CHOFER;
        u.negocio = n;
        String contrasena = contrasenaNueva();
        u.contrasenaHash = Contrasenas.cifrar(contrasena);
        u.persist();
        TaxiChofer f = TaxiChofer.de(u);
        aplicar(f, e);
        Bitacora.anotar(sesion.usuario(), n, CHOFER, u.id, "Dio de alta al chofer " + u.nombre, describir(u, f));
        return Response.status(Status.CREATED).entity(new ChoferNuevo(choferDto(n, u), contrasena)).build();
    }

    @PUT
    @Path("/choferes/{id}")
    @Transactional
    public ChoferDto editarChofer(@PathParam("slug") String slug, @PathParam("id") Long id,
                                  @Valid @NotNull EdicionChofer e) {
        Negocio n = sitio(slug);
        Usuario u = chofer(n, id);
        TaxiChofer f = TaxiChofer.de(u);
        String antes = describir(u, f);
        u.nombre = e.nombre().trim();
        u.telefono = telefonoLibre(e.telefono(), u);
        if (e.activo() != null) {
            u.activo = e.activo();
        }
        aplicar(f, e);
        String despues = describir(u, f);
        if (!antes.equals(despues)) {
            Bitacora.anotar(sesion.usuario(), n, CHOFER, u.id, "Editó al chofer " + u.nombre, antes + " → " + despues);
        }
        return choferDto(n, u);
    }

    /** Contraseña nueva para el chofer (la olvidó): solo se ve en esta respuesta. */
    @POST
    @Path("/choferes/{id}/contrasena")
    @Transactional
    public ChoferNuevo contrasena(@PathParam("slug") String slug, @PathParam("id") Long id) {
        Negocio n = sitio(slug);
        Usuario u = chofer(n, id);
        String contrasena = contrasenaNueva();
        u.contrasenaHash = Contrasenas.cifrar(contrasena);
        u.intentosFallidos = 0;
        u.bloqueadoHasta = null;
        Bitacora.anotar(sesion.usuario(), n, CHOFER, u.id, "Le dio contraseña nueva al chofer " + u.nombre, null);
        return new ChoferNuevo(choferDto(n, u), contrasena);
    }

    private static void aplicar(TaxiChofer f, EdicionChofer e) {
        f.licencia = limpio(e.licencia() == null ? null : e.licencia().toUpperCase());
        f.licenciaVence = e.licenciaVence();
        f.notas = limpio(e.notas());
        f.actualizado = Instant.now();
    }

    private static String describir(Usuario u, TaxiChofer f) {
        List<String> p = new ArrayList<>();
        p.add(u.nombre);
        p.add("tel. " + u.telefono);
        p.add("licencia " + (f.licencia == null ? "sin capturar" : f.licencia)
                + (f.licenciaVence == null ? "" : " vence " + f.licenciaVence));
        if (f.notas != null) p.add("notas: " + f.notas);
        if (!u.activo) p.add("sin acceso");
        return String.join(", ", p);
    }

    private ChoferDto choferDto(Negocio n, Usuario u) {
        TaxiChofer f = TaxiChofer.<TaxiChofer>findByIdOptional(u.id).orElse(null);
        String titular = TaxiUnidad.<TaxiUnidad>find("negocio = ?1 and titular = ?2", n, u).firstResultOptional()
                .map(x -> x.numero).orElse(null);
        String delDia = ChoferDia.<ChoferDia>find("chofer = ?1 and llave.fecha = ?2", u, hoy()).firstResultOptional()
                .map(x -> x.unidad.numero).orElse(null);
        LocalDate vence = f == null ? null : f.licenciaVence;
        return new ChoferDto(u.id, u.nombre, u.telefono, u.activo, f == null ? null : f.licencia, vence,
                vence != null && vence.isBefore(hoy()), f == null ? null : f.notas, titular, delDia, u.dePrueba, u.avatar);
    }

    private static Usuario chofer(Negocio n, Long id) {
        Usuario u = Usuario.findById(id);
        if (u == null || !Rol.CHOFER.equals(u.rol) || u.negocio == null || !u.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese chofer en el sitio.");
        }
        return u;
    }

    // ------------------------------------------------------------------ Chofer del día

    @GET
    @Path("/hoy")
    @Transactional
    public List<UnidadHoy> hoy(@PathParam("slug") String slug) {
        return unidadesHoy(sitio(slug));
    }

    /** Asigna (o quita, con choferId vacío) quién maneja la unidad hoy. */
    @PUT
    @Path("/hoy/{unidadId}")
    @Transactional
    public List<UnidadHoy> asignar(@PathParam("slug") String slug, @PathParam("unidadId") Long unidadId,
                                   @NotNull AsignacionHoy a) {
        Negocio n = sitio(slug);
        TaxiUnidad unidad = unidad(n, unidadId);
        LocalDate hoy = hoy();
        Usuario quien = sesion.usuario();
        ChoferDia actual = ChoferDia.findById(new ChoferDia.Llave(unidad.id, hoy));
        String antes = actual == null ? "nadie" : actual.chofer.nombre;
        if (a.choferId() == null) {
            if (actual != null) {
                actual.delete();
                Bitacora.anotar(quien, n, CHOFER_DIA, unidad.id, "Dejó sin chofer la " + unidad.etiqueta() + " hoy",
                        antes + " → nadie");
            }
            return unidadesHoy(n);
        }
        asignarHoy(n, unidad, chofer(n, a.choferId()), quien);
        return unidadesHoy(n);
    }

    /** Pone al chofer en la unidad hoy (si no estaba ya) y lo anota en el historial. */
    static void asignarHoy(Negocio n, TaxiUnidad unidad, Usuario chofer, Usuario quien) {
        LocalDate hoy = hoy();
        ChoferDia actual = ChoferDia.findById(new ChoferDia.Llave(unidad.id, hoy));
        String antes = actual == null ? "nadie" : actual.chofer.nombre;
        if (!unidad.activa) {
            throw Errores.de(Status.CONFLICT, "La " + unidad.etiqueta() + " está fuera de servicio.");
        }
        if (!chofer.activo) {
            throw Errores.de(Status.CONFLICT, chofer.nombre + " no tiene acceso; actívalo primero.");
        }
        ChoferDia otra = ChoferDia.<ChoferDia>find("chofer = ?1 and llave.fecha = ?2", chofer, hoy).firstResultOptional()
                .orElse(null);
        if (otra != null && !otra.unidad.id.equals(unidad.id)) {
            throw Errores.de(Status.CONFLICT, chofer.nombre + " ya maneja hoy la unidad " + otra.unidad.numero
                    + ". Quítalo de esa unidad primero.");
        }
        if (actual == null) {
            actual = new ChoferDia();
            actual.llave = new ChoferDia.Llave(unidad.id, hoy);
            actual.unidad = unidad;
        } else if (actual.chofer.id.equals(chofer.id)) {
            return;
        }
        actual.chofer = chofer;
        actual.asignadoPor = quien;
        actual.actualizado = Instant.now();
        actual.persist();
        boolean titular = unidad.titular != null && unidad.titular.id.equals(chofer.id);
        Bitacora.anotar(quien, n, CHOFER_DIA, unidad.id,
                "Hoy la " + unidad.etiqueta() + " la maneja " + chofer.nombre,
                antes + " → " + chofer.nombre + (titular ? " (titular)"
                        : unidad.titular == null ? "" : " (suplente de " + unidad.titular.nombre + ")"));
    }

    static List<UnidadHoy> unidadesHoy(Negocio n) {
        LocalDate hoy = hoy();
        Map<Long, ChoferDia> asignadas = ChoferDia.<ChoferDia>list("unidad.negocio = ?1 and llave.fecha = ?2", n, hoy)
                .stream().collect(Collectors.toMap(c -> c.unidad.id, Function.identity()));
        return TaxiUnidad.<TaxiUnidad>list("negocio = ?1 and activa = true", n).stream()
                .sorted(TaxiPanelResource::porNumero)
                .map(u -> {
                    ChoferDia c = asignadas.get(u.id);
                    if (c != null) {
                        return new UnidadHoy(UnidadDto.de(u), ChoferBreve.de(c.chofer), true,
                                c.asignadoPor == null ? null : c.asignadoPor.nombre, c.actualizado);
                    }
                    // El titular se sugiere si no maneja ya otra unidad hoy.
                    Usuario sugerido = u.titular != null && u.titular.activo
                            && asignadas.values().stream().noneMatch(d -> d.chofer.id.equals(u.titular.id))
                            ? u.titular : null;
                    return new UnidadHoy(UnidadDto.de(u), ChoferBreve.de(sugerido), false, null, null);
                })
                .toList();
    }

    // ------------------------------------------------------------------ Pase de lista

    /**
     * Pase de lista de hoy: cada unidad en servicio con su chofer (confirmado o el titular sugerido) y,
     * al final, los choferes que se movieron hoy pero ya no tienen unidad (p. ej. faltó y lo cubrieron).
     */
    @GET
    @Path("/lista")
    @Transactional
    public List<FilaLista> lista(@PathParam("slug") String slug) {
        return lista(sitio(slug));
    }

    private static List<FilaLista> lista(Negocio n) {
        Instant ahora = Instant.now();
        Map<Long, List<MovimientoAsistencia>> movs = Asistencia.delDia(n, hoy());
        Map<Long, String> enViaje = Viaje.<Viaje>list("negocio = ?1 and estado in ?2", n, Viaje.CON_CHOFER).stream()
                .collect(Collectors.toMap(v -> v.chofer.id, v -> v.pedido.folio, (a, b) -> a));
        List<FilaLista> filas = new ArrayList<>();
        java.util.Set<Long> vistos = new java.util.HashSet<>();
        for (UnidadHoy h : unidadesHoy(n)) {
            Asistencia.EstadoDia dia = h.chofer() == null ? null : Asistencia.estado(movs.get(h.chofer().id()), ahora);
            if (h.chofer() != null) vistos.add(h.chofer().id());
            filas.add(new FilaLista(h.unidad(), h.chofer(), h.confirmado(), dia,
                    dia == null ? List.of() : Asistencia.permitidos(dia, true),
                    h.chofer() == null ? null : enViaje.get(h.chofer().id())));
        }
        movs.forEach((choferId, lista) -> {
            if (vistos.add(choferId)) {
                Asistencia.EstadoDia dia = Asistencia.estado(lista, ahora);
                filas.add(new FilaLista(null, ChoferBreve.de(lista.get(0).chofer), false, dia,
                        Asistencia.permitidos(dia, true).stream().filter(t -> !Asistencia.LLEGADA.equals(t)).toList(),
                        enViaje.get(choferId)));
            }
        });
        return filas;
    }

    /**
     * La base registra un movimiento del chofer. Al pasarle lista a un titular sugerido, queda
     * confirmado como chofer del día de su unidad.
     */
    @POST
    @Path("/lista/{choferId}")
    @Transactional
    public List<FilaLista> marcar(@PathParam("slug") String slug, @PathParam("choferId") Long choferId,
                                  @Valid @NotNull MovimientoNuevo m) {
        Negocio n = sitio(slug);
        Usuario chofer = chofer(n, choferId);
        Usuario quien = sesion.usuario();
        String tipo = m.tipo().trim().toUpperCase();
        LocalDate hoy = hoy();
        TaxiUnidad unidad = ChoferDia.<ChoferDia>find("chofer = ?1 and llave.fecha = ?2", chofer, hoy)
                .firstResultOptional().map(d -> d.unidad).orElse(null);
        if (unidad == null && (Asistencia.LLEGADA.equals(tipo) || Asistencia.FALTA.equals(tipo))) {
            TaxiUnidad suya = TaxiUnidad.<TaxiUnidad>find("negocio = ?1 and titular = ?2 and activa = true", n, chofer)
                    .firstResultOptional()
                    .filter(u -> ChoferDia.findById(new ChoferDia.Llave(u.id, hoy)) == null)
                    .orElse(null);
            if (suya == null && Asistencia.LLEGADA.equals(tipo)) {
                throw Errores.de(Status.CONFLICT, chofer.nombre + " no tiene unidad hoy. Asígnale una en «Chofer del día».");
            }
            unidad = suya;
            if (Asistencia.LLEGADA.equals(tipo)) {
                asignarHoy(n, unidad, chofer, quien);
            }
        }
        Asistencia.registrar(n, TaxiSitio.de(n), chofer, unidad, tipo, m.motivo(), quien, true);
        return lista(n);
    }

    // ------------------------------------------------------------------ Viajes

    @GET
    @Path("/viajes")
    @Transactional
    public ViajesSitio viajes(@PathParam("slug") String slug) {
        Negocio n = sitio(slug);
        viajes.procesarProgramados(Instant.now());
        return viajesDe(n);
    }

    private static ViajesSitio viajesDe(Negocio n) {
        List<Viajes.ViajeDto> activos = Viaje.<Viaje>list("negocio = ?1 and estado in ?2 order by creado", n, Viaje.ACTIVOS)
                .stream().map(v -> Viajes.dto(v, false)).toList();
        Instant inicio = hoy().atStartOfDay(mx.sierrasurenlinea.plataforma.comun.Hora.ZONA).toInstant();
        List<Viajes.ViajeDto> deHoy = Viaje.<Viaje>list("negocio = ?1 and estado not in ?2 and creado >= ?3 order by creado desc",
                n, Viaje.ACTIVOS, inicio).stream().map(v -> Viajes.dto(v, false)).toList();
        List<Viajes.ViajeDto> programados = Viaje.<Viaje>list("negocio = ?1 and estado = ?2 order by programadoPara",
                n, Viaje.PROGRAMADO).stream().map(v -> Viajes.dto(v, false)).toList();
        return new ViajesSitio(activos, programados, deHoy);
    }

    /** La base asigna (o reasigna) el viaje a un chofer en servicio. */
    @PUT
    @Path("/viajes/{id}/chofer")
    @Transactional
    public ViajesSitio asignarViaje(@PathParam("slug") String slug, @PathParam("id") Long id, @NotNull AsignacionHoy a) {
        Negocio n = sitio(slug);
        Viaje v = delSitio(n, id);
        if (a.choferId() == null) {
            throw Errores.de(Status.BAD_REQUEST, "Elige el chofer.");
        }
        viajes.asignar(v, chofer(n, a.choferId()), sesion.usuario());
        return viajesDe(n);
    }

    /** Reserva (o quita, con choferId null) el chofer de un viaje programado. */
    @PUT
    @Path("/viajes/{id}/reserva")
    @Transactional
    public ViajesSitio reservar(@PathParam("slug") String slug, @PathParam("id") Long id, @NotNull Reserva r) {
        Negocio n = sitio(slug);
        viajes.reservar(delSitio(n, id), r.choferId() == null ? null : chofer(n, r.choferId()), sesion.usuario());
        return viajesDe(n);
    }

    @POST
    @Path("/viajes/{id}/cancelar")
    @Transactional
    public ViajesSitio cancelarViaje(@PathParam("slug") String slug, @PathParam("id") Long id, Viajes.Motivo m) {
        Negocio n = sitio(slug);
        viajes.cancelar(delSitio(n, id), MensajeViaje.BASE, m == null ? null : m.motivo(), sesion.usuario(), null);
        return viajesDe(n);
    }

    @POST
    @Path("/viajes/{id}/mensajes")
    @Transactional
    public ViajesSitio mensajeViaje(@PathParam("slug") String slug, @PathParam("id") Long id,
                                    @Valid @NotNull Viajes.Texto t) {
        Negocio n = sitio(slug);
        viajes.mensaje(delSitio(n, id), MensajeViaje.BASE, t.texto());
        return viajesDe(n);
    }

    private static Viaje delSitio(Negocio n, Long id) {
        Viaje v = Viajes.paraCambiar(id);
        if (!v.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese viaje.");
        }
        return v;
    }

    // ------------------------------------------------------------------ Mapa del sitio

    /**
     * Un taxi en el mapa de la base. {@code estado}: el del pase de lista; {@code enViaje}: folio si trae
     * uno; {@code vigente}: la ubicación es de los últimos 3 min (si no, se pinta en gris).
     */
    public record TaxiMapa(ChoferBreve chofer, String unidad, String estado, String enViaje, BigDecimal lat,
                           BigDecimal lng, Integer rumbo, Instant actualizado, boolean vigente) {
    }

    @GET
    @Path("/mapa")
    @Transactional
    public List<TaxiMapa> mapa(@PathParam("slug") String slug) {
        Negocio n = sitio(slug);
        Instant ahora = Instant.now();
        LocalDate hoy = hoy();
        Map<Long, List<MovimientoAsistencia>> movs = Asistencia.delDia(n, hoy);
        Map<Long, String> unidades = ChoferDia.<ChoferDia>list("unidad.negocio = ?1 and llave.fecha = ?2", n, hoy).stream()
                .collect(Collectors.toMap(d -> d.chofer.id, d -> d.unidad.numero, (a, b) -> a));
        Map<Long, String> enViaje = Viaje.<Viaje>list("negocio = ?1 and estado in ?2", n, Viaje.CON_CHOFER).stream()
                .collect(Collectors.toMap(v -> v.chofer.id, v -> v.pedido.folio, (a, b) -> a));
        return UbicacionChofer.<UbicacionChofer>list("negocio = ?1 and actualizado > ?2", n, ahora.minus(UbicacionChofer.EN_MAPA))
                .stream().map(u -> {
                    Usuario c = Usuario.findById(u.choferId);
                    return new TaxiMapa(ChoferBreve.de(c), unidades.get(c.id), Asistencia.estado(movs.get(c.id), ahora).estado(),
                            enViaje.get(c.id), u.lat, u.lng, u.rumbo, u.actualizado, u.vigente(ahora));
                }).toList();
    }

    // ------------------------------------------------------------------ Foto del chofer

    /** Permiso para subir la foto del chofer (la que verá el pasajero); luego se guarda con PUT. */
    @POST
    @Path("/choferes/{id}/foto")
    @Transactional
    public mx.sierrasurenlinea.plataforma.fotos.Avatares.PermisoFoto pedirFoto(@PathParam("slug") String slug, @PathParam("id") Long id,
                                                             @NotNull SolicitudFoto s) {
        Usuario u = chofer(sitio(slug), id);
        return avatares.permiso(mx.sierrasurenlinea.plataforma.fotos.Avatares.carpetaDeUsuario(u.id), s.tipo(), s.bytes());
    }

    @PUT
    @Path("/choferes/{id}/foto")
    @Transactional
    public ChoferDto guardarFoto(@PathParam("slug") String slug, @PathParam("id") Long id, @NotNull EdicionFoto e) {
        Negocio n = sitio(slug);
        Usuario u = chofer(n, id);
        String carpeta = mx.sierrasurenlinea.plataforma.fotos.Avatares.carpetaDeUsuario(u.id);
        String antes = u.avatar;
        u.avatar = avatares.validar(e.avatar(), carpeta);
        if (!Objects.equals(antes, u.avatar)) {
            avatares.borrarAnterior(antes, u.avatar, carpeta);
            Bitacora.anotar(sesion.usuario(), n, CHOFER, u.id,
                    (u.avatar == null ? "Quitó la foto de " : "Cambió la foto de ") + u.nombre,
                    (antes == null ? "sin foto" : "foto anterior") + " → " + (u.avatar == null ? "sin foto" : "foto nueva"));
        }
        return choferDto(n, u);
    }

    // ------------------------------------------------------------------ Utilidades

    private static String limpio(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    static String telefonoLibre(String telefono, Usuario excepto) {
        String t = Cliente.normalizarTelefono(telefono);
        if (t == null) {
            throw Errores.de(Status.BAD_REQUEST, "El teléfono debe tener 10 dígitos.");
        }
        Usuario.<Usuario>find("telefono", t).firstResultOptional()
                .filter(otro -> excepto == null || !Objects.equals(otro.id, excepto.id))
                .ifPresent(otro -> {
                    throw Errores.de(Status.CONFLICT, "El teléfono " + t + " ya es de " + otro.nombre + ".");
                });
        return t;
    }

    /** 12 letras en tres grupos («abcd-efgh-jkmn»): fácil de dictar por teléfono. */
    static String contrasenaNueva() {
        StringBuilder sb = new StringBuilder(14);
        for (int i = 0; i < 12; i++) {
            if (i > 0 && i % 4 == 0) sb.append('-');
            sb.append(LETRAS.charAt(AZAR.nextInt(LETRAS.length())));
        }
        return sb.toString();
    }

    public record EdicionMapaPasajero(boolean activo) {
    }

    /**
     * Si los taxis libres del sitio aparecen en el mapa del pasajero (en ubicación aproximada). Solo lo
     * cambia el administrador de la plataforma.
     */
    @PUT
    @Path("/mapa-pasajero")
    @Transactional
    public Resumen mapaPasajero(@PathParam("slug") String slug, @NotNull EdicionMapaPasajero e) {
        Negocio n = sitio(slug);
        Usuario u = sesion.usuario();
        if (!u.esDueno()) {
            throw Errores.de(Status.FORBIDDEN, "El mapa de taxis para pasajeros solo lo activa el administrador.");
        }
        TaxiSitio t = TaxiSitio.de(n);
        if (t.mapaPasajero != e.activo()) {
            t.mapaPasajero = e.activo();
            t.actualizado = Instant.now();
            Bitacora.anotar(u, n, "NEGOCIO", n.id,
                    e.activo() ? "Activó el mapa de taxis libres para pasajeros" : "Apagó el mapa de taxis libres para pasajeros",
                    e.activo() ? "Apagado → Activo" : "Activo → Apagado");
        }
        return resumen(slug);
    }
}
