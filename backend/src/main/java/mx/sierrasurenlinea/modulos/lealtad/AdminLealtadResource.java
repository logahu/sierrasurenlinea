package mx.sierrasurenlinea.modulos.lealtad;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.ordenes.Pedido;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Programa de lealtad de un negocio, desde el panel: activarlo o apagarlo, las reglas de sellos y puntos,
 * el catálogo de premios, los canjes por entregar y la tarjeta de un cliente (servicio gratis y ajustes).
 * Lo usan el administrador y el encargado del negocio.
 */
@Path("/api/admin/negocios/{slug}/lealtad")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
public class AdminLealtadResource {

    static final String ENTIDAD = "LEALTAD";

    @Inject
    SesionActual sesion;

    public record Configuracion(boolean activo, boolean sellosActivo, int sellosMeta, BigDecimal gratisTope,
                                boolean puntosActivo, int pesosPorPunto, String terminos,
                                long clientes, long canjesPendientes) {
    }

    public record EdicionConfiguracion(
            boolean activo,
            boolean sellosActivo,
            @Min(value = 2, message = "La meta mínima es de 2 servicios.")
            @Max(value = 50, message = "La meta máxima es de 50 servicios.") int sellosMeta,
            @DecimalMin(value = "0", message = "El tope no puede ser negativo.")
            @DecimalMax(value = "100000", message = "El tope es demasiado alto.") BigDecimal gratisTope,
            boolean puntosActivo,
            @Min(value = 1, message = "Mínimo 1 peso por punto.")
            @Max(value = 1000, message = "Máximo 1000 pesos por punto.") int pesosPorPunto,
            @Size(max = 600, message = "Máximo 600 letras.") String terminos) {
    }

    public record RecompensaDto(Long id, String nombre, String descripcion, int puntos, Integer existencias,
                                String fotoUrl, boolean activa, int orden) {
        static RecompensaDto de(Recompensa r) {
            return new RecompensaDto(r.id, r.nombre, r.descripcion, r.puntos, r.existencias, r.fotoUrl, r.activa,
                    r.orden);
        }
    }

    public record EdicionRecompensa(
            @NotBlank(message = "Escribe el nombre del premio.") @Size(max = 80, message = "Máximo 80 letras.") String nombre,
            @Size(max = 300, message = "Máximo 300 letras.") String descripcion,
            @Min(value = 1, message = "El premio debe costar al menos 1 punto.")
            @Max(value = 100000, message = "Demasiados puntos.") int puntos,
            @Min(value = 0, message = "Las existencias no pueden ser negativas.") Integer existencias,
            @Size(max = 500) String fotoUrl,
            boolean activa,
            int orden) {
    }

    public record MovimientoDto(Long id, String tipo, int puntos, int sellos, String estado, String detalle,
                                String clienteNombre, String clienteTelefono, String recompensa, String folio,
                                Instant creado) {
        static MovimientoDto de(MovimientoLealtad m) {
            return new MovimientoDto(m.id, m.tipo, m.puntos, m.sellos, m.estado, m.detalle, m.cliente.nombre,
                    m.cliente.telefono, m.recompensa == null ? null : m.recompensa.nombre,
                    m.pedido == null ? null : m.pedido.folio, m.creado);
        }
    }

    public record Tarjeta(Long clienteId, String nombre, String telefono, Lealtad.Saldo saldo,
                          List<MovimientoDto> movimientos) {
    }

    public record CambioCanje(@NotBlank String estado) {
    }

    public record ServicioGratis(@Size(max = 20) String folio, @Size(max = 200) String detalle) {
    }

    public record Ajuste(int puntos, int sellos,
                         @NotBlank(message = "Escribe el motivo del ajuste.") @Size(max = 200) String motivo) {
    }

    // ---------------------------------------------------------------- Configuración

    @GET
    @Transactional
    public Configuracion configuracion(@PathParam("slug") String slug) {
        Negocio n = sesion.negocioEditable(slug);
        return dto(n, NegocioLealtad.de(n));
    }

    @PUT
    @Transactional
    public Configuracion guardar(@PathParam("slug") String slug, @Valid @NotNull EdicionConfiguracion e) {
        Negocio n = sesion.negocioEditable(slug);
        if (e.activo() && !e.sellosActivo() && !e.puntosActivo()) {
            throw Errores.de(Status.BAD_REQUEST, "Activa los sellos, los puntos o ambos.");
        }
        NegocioLealtad l = NegocioLealtad.deOCrear(n);
        boolean antes = l.activo;
        l.activo = e.activo();
        l.sellosActivo = e.sellosActivo();
        l.sellosMeta = e.sellosMeta();
        l.gratisTope = e.gratisTope() == null || e.gratisTope().signum() == 0 ? null : e.gratisTope();
        l.puntosActivo = e.puntosActivo();
        l.pesosPorPunto = e.pesosPorPunto();
        String t = e.terminos() == null ? null : e.terminos().trim();
        l.terminos = t == null || t.isEmpty() ? null : t;
        l.actualizado = Instant.now();
        String accion = antes == l.activo ? "Cambió el programa de lealtad"
                : l.activo ? "Activó el programa de lealtad" : "Desactivó el programa de lealtad";
        Bitacora.anotar(sesion.usuario(), n, ENTIDAD, n.id, accion,
                "Sellos: " + (l.sellosActivo ? "cada " + l.sellosMeta : "no") + " · Puntos: "
                        + (l.puntosActivo ? "1 por cada $" + l.pesosPorPunto : "no"));
        return dto(n, l);
    }

    private static Configuracion dto(Negocio n, NegocioLealtad l) {
        long clientes = MovimientoLealtad.getEntityManager().createQuery(
                        "select count(distinct m.cliente) from MovimientoLealtad m where m.negocio = ?1", Long.class)
                .setParameter(1, n).getSingleResult();
        long pendientes = MovimientoLealtad.count("negocio = ?1 and tipo = ?2 and estado = ?3", n,
                MovimientoLealtad.CANJE, MovimientoLealtad.PENDIENTE);
        return new Configuracion(l.activo, l.sellosActivo, l.sellosMeta, l.gratisTope, l.puntosActivo,
                l.pesosPorPunto, l.terminos, clientes, pendientes);
    }

    // ---------------------------------------------------------------- Premios

    @GET
    @Path("/recompensas")
    @Transactional
    public List<RecompensaDto> recompensas(@PathParam("slug") String slug) {
        Negocio n = sesion.negocioEditable(slug);
        return Recompensa.<Recompensa>list("negocio = ?1 order by activa desc, orden, puntos, id", n).stream()
                .map(RecompensaDto::de).toList();
    }

    @POST
    @Path("/recompensas")
    @Transactional
    public Response crearRecompensa(@PathParam("slug") String slug, @Valid @NotNull EdicionRecompensa e) {
        Negocio n = sesion.negocioEditable(slug);
        Recompensa r = new Recompensa();
        r.negocio = n;
        aplicar(r, e);
        r.persist();
        Bitacora.anotar(sesion.usuario(), n, ENTIDAD, r.id, "Agregó el premio " + r.nombre, r.puntos + " puntos");
        return Response.status(Status.CREATED).entity(RecompensaDto.de(r)).build();
    }

    @PUT
    @Path("/recompensas/{id}")
    @Transactional
    public RecompensaDto editarRecompensa(@PathParam("slug") String slug, @PathParam("id") Long id,
                                          @Valid @NotNull EdicionRecompensa e) {
        Negocio n = sesion.negocioEditable(slug);
        Recompensa r = recompensa(n, id);
        aplicar(r, e);
        Bitacora.anotar(sesion.usuario(), n, ENTIDAD, r.id, "Editó el premio " + r.nombre,
                r.puntos + " puntos" + (r.activa ? "" : " (oculto)"));
        return RecompensaDto.de(r);
    }

    private static void aplicar(Recompensa r, EdicionRecompensa e) {
        r.nombre = e.nombre().trim();
        String d = e.descripcion() == null ? null : e.descripcion().trim();
        r.descripcion = d == null || d.isEmpty() ? null : d;
        r.puntos = e.puntos();
        r.existencias = e.existencias();
        String f = e.fotoUrl() == null ? null : e.fotoUrl().trim();
        r.fotoUrl = f == null || f.isEmpty() ? null : f;
        r.activa = e.activa();
        r.orden = e.orden();
    }

    private static Recompensa recompensa(Negocio n, Long id) {
        Recompensa r = Recompensa.findById(id);
        if (r == null || !r.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese premio.");
        }
        return r;
    }

    // ---------------------------------------------------------------- Canjes

    @GET
    @Path("/canjes")
    @Transactional
    public List<MovimientoDto> canjes(@PathParam("slug") String slug,
                                      @QueryParam("pendientes") @DefaultValue("true") boolean pendientes) {
        Negocio n = sesion.negocioEditable(slug);
        String q = "select m from MovimientoLealtad m join fetch m.cliente left join fetch m.recompensa"
                + " where m.negocio = ?1 and m.tipo = ?2 and m.estado " + (pendientes ? "= 'PENDIENTE'" : "<> 'PENDIENTE'")
                + " order by m.creado " + (pendientes ? "asc" : "desc");
        return MovimientoLealtad.<MovimientoLealtad>find(q, n, MovimientoLealtad.CANJE).page(0, 100).list().stream()
                .map(MovimientoDto::de).toList();
    }

    /** El negocio entrega el premio o cancela el canje (los puntos regresan al cliente). */
    @PUT
    @Path("/canjes/{id}")
    @Transactional
    public MovimientoDto cambiarCanje(@PathParam("slug") String slug, @PathParam("id") Long id,
                                      @Valid @NotNull CambioCanje c) {
        Negocio n = sesion.negocioEditable(slug);
        MovimientoLealtad m = MovimientoLealtad.findById(id);
        if (m == null || !m.negocio.id.equals(n.id) || !MovimientoLealtad.CANJE.equals(m.tipo)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese canje.");
        }
        if (!MovimientoLealtad.PENDIENTE.equals(m.estado)) {
            throw Errores.de(Status.CONFLICT, "Ese canje ya se había cerrado.");
        }
        Usuario u = sesion.usuario();
        switch (c.estado()) {
            case MovimientoLealtad.ENTREGADO -> {
                m.estado = MovimientoLealtad.ENTREGADO;
                m.actualizado = Instant.now();
            }
            case MovimientoLealtad.CANCELADO -> Lealtad.cancelarCanje(m);
            default -> throw Errores.de(Status.BAD_REQUEST, "Estado no válido.");
        }
        m.usuario = u;
        Bitacora.anotar(u, n, ENTIDAD, m.id,
                (MovimientoLealtad.ENTREGADO.equals(m.estado) ? "Entregó " : "Canceló el canje de ")
                        + m.recompensa.nombre + " a " + m.cliente.nombre, -m.puntos + " puntos");
        return MovimientoDto.de(m);
    }

    // ---------------------------------------------------------------- Tarjeta de un cliente

    @GET
    @Path("/clientes/{telefono}")
    @Transactional
    public Tarjeta tarjeta(@PathParam("slug") String slug, @PathParam("telefono") String telefono) {
        Negocio n = sesion.negocioEditable(slug);
        return tarjeta(n, cliente(telefono));
    }

    /** Aplica el servicio gratis que el cliente ya ganó (descuenta los sellos de la meta). */
    @POST
    @Path("/clientes/{telefono}/gratis")
    @Transactional
    public Tarjeta servicioGratis(@PathParam("slug") String slug, @PathParam("telefono") String telefono,
                                  @Valid @NotNull ServicioGratis g) {
        Negocio n = sesion.negocioEditable(slug);
        NegocioLealtad cfg = NegocioLealtad.de(n);
        if (!cfg.daSellos()) {
            throw Errores.de(Status.CONFLICT, "Los sellos no están activos en este negocio.");
        }
        Cliente c = cliente(telefono);
        Lealtad.Saldo s = Lealtad.saldo(n, c);
        if (s.gratisDisponibles() < 1) {
            throw Errores.de(Status.CONFLICT, "Le faltan " + s.sellosParaElSiguiente() + " servicios para el gratis.");
        }
        Pedido p = null;
        if (g.folio() != null && !g.folio().isBlank()) {
            p = Pedido.<Pedido>find("folio", g.folio().trim().toUpperCase()).firstResultOptional()
                    .filter(x -> x.negocio.id.equals(n.id))
                    .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe el pedido " + g.folio() + "."));
            if (MovimientoLealtad.count("pedido = ?1 and tipo = ?2", p, MovimientoLealtad.GRATIS) > 0) {
                throw Errores.de(Status.CONFLICT, "Ese pedido ya se dio gratis.");
            }
        }
        Usuario u = sesion.usuario();
        MovimientoLealtad m = nuevo(n, c, MovimientoLealtad.GRATIS, u);
        m.pedido = p;
        m.sellos = -cfg.sellosMeta;
        String d = g.detalle() == null || g.detalle().isBlank() ? "Servicio gratis" : g.detalle().trim();
        m.detalle = d + (p == null ? "" : " (" + p.folio + ")");
        m.persist();
        Bitacora.anotar(u, n, ENTIDAD, m.id, "Dio un servicio gratis a " + c.nombre, m.detalle);
        return tarjeta(n, c);
    }

    @POST
    @Path("/clientes/{telefono}/ajuste")
    @Transactional
    public Tarjeta ajuste(@PathParam("slug") String slug, @PathParam("telefono") String telefono,
                          @Valid @NotNull Ajuste a) {
        Negocio n = sesion.negocioEditable(slug);
        if (a.puntos() == 0 && a.sellos() == 0) {
            throw Errores.de(Status.BAD_REQUEST, "Escribe los puntos o sellos del ajuste.");
        }
        Cliente c = cliente(telefono);
        Lealtad.Saldo s = Lealtad.saldo(n, c);
        if (s.puntos() + a.puntos() < 0 || s.sellos() + a.sellos() < 0) {
            throw Errores.de(Status.CONFLICT, "El saldo no puede quedar negativo.");
        }
        Usuario u = sesion.usuario();
        MovimientoLealtad m = nuevo(n, c, MovimientoLealtad.AJUSTE, u);
        m.puntos = a.puntos();
        m.sellos = a.sellos();
        m.detalle = a.motivo().trim();
        m.persist();
        Bitacora.anotar(u, n, ENTIDAD, m.id, "Ajustó la tarjeta de " + c.nombre,
                a.puntos() + " puntos, " + a.sellos() + " sellos: " + m.detalle);
        return tarjeta(n, c);
    }

    private static MovimientoLealtad nuevo(Negocio n, Cliente c, String tipo, Usuario u) {
        MovimientoLealtad m = new MovimientoLealtad();
        m.negocio = n;
        m.cliente = c;
        m.tipo = tipo;
        m.usuario = u;
        m.creado = Instant.now();
        m.actualizado = m.creado;
        return m;
    }

    private static Cliente cliente(String telefono) {
        String tel = Cliente.normalizarTelefono(telefono);
        if (tel == null) {
            throw Errores.de(Status.BAD_REQUEST, "Escribe un teléfono de 10 dígitos.");
        }
        return Cliente.porTelefono(tel)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No hay un cliente con ese teléfono."));
    }

    static Tarjeta tarjeta(Negocio n, Cliente c) {
        List<MovimientoDto> movs = MovimientoLealtad.<MovimientoLealtad>find(
                        "select m from MovimientoLealtad m join fetch m.cliente left join fetch m.recompensa"
                                + " left join fetch m.pedido where m.negocio = ?1 and m.cliente = ?2 order by m.creado desc, m.id desc",
                        n, c).page(0, 50).list().stream().map(MovimientoDto::de).toList();
        return new Tarjeta(c.id, c.nombre, c.telefono, Lealtad.saldo(n, c), movs);
    }
}
