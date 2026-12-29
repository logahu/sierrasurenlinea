package mx.sierrasurenlinea.plataforma.clientes.resource;

import mx.sierrasurenlinea.plataforma.clientes.Cliente;
import mx.sierrasurenlinea.plataforma.clientes.ClienteDto;
import mx.sierrasurenlinea.plataforma.clientes.SesionCliente;

import io.quarkus.elytron.security.common.BcryptUtil;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.smallrye.jwt.build.Jwt;
import jakarta.annotation.security.PermitAll;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.seguridad.Contrasenas;
import mx.sierrasurenlinea.plataforma.comun.Errores;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * Cuenta del cliente: registro con teléfono y contraseña, inicio de sesión (30 días),
 * y sus datos. Sus pedidos y sus avisos push los sirve el módulo de pedidos
 * ({@code PedidosClienteResource}, {@code PushClienteResource}) en la misma ruta.
 */
@Path("/api/clientes")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ClienteResource {

    @jakarta.inject.Inject
    mx.sierrasurenlinea.plataforma.fotos.Avatares avatares;

    /** Versión vigente del aviso de privacidad (cámbiala si cambias el texto del aviso). */
    public static final String VERSION_PRIVACIDAD = "2026-12-24";
    /** Versión vigente de los términos y condiciones (cámbiala si cambias su texto). */
    public static final String VERSION_TERMINOS = "2026-12-10";
    static final Duration DURACION_SESION = Duration.ofDays(30);
    static final int INTENTOS_MAXIMOS = 5;
    static final Duration ESPERA = Duration.ofMinutes(15);
    private static final String HASH_SIMULADO = BcryptUtil.bcryptHash("no-es-una-contrasena-real");

    @Inject
    mx.sierrasurenlinea.plataforma.clientes.EnlacesAcceso enlaces;

    @Inject
    SesionCliente sesion;

    @Inject
    mx.sierrasurenlinea.plataforma.seguridad.LimitesAcceso limites;

    @jakarta.ws.rs.core.Context
    io.vertx.core.http.HttpServerRequest peticion;

    public record Registro(
            @NotBlank(message = "Escribe tu nombre.") @Size(max = 80) String nombre,
            @NotBlank(message = "Escribe tu teléfono.") String telefono,
            @NotBlank(message = "Escribe una contraseña.") String contrasena,
            @Email(message = "El correo no es válido.") @Size(max = 120) String correo,
            @AssertTrue(message = "Para crear tu cuenta debes aceptar el aviso de privacidad.") boolean aceptaPrivacidad,
            @AssertTrue(message = "Para crear tu cuenta debes aceptar los términos y condiciones.") boolean aceptaTerminos,
            /** Permiso aparte (opcional) para recibir promociones y novedades. */
            boolean aceptaPromociones) {
    }

    public record Entrar(@NotBlank String telefono, @NotBlank String contrasena) {
    }

    public record Edicion(
            @NotBlank(message = "Escribe tu nombre.") @Size(max = 80) String nombre,
            @Email(message = "El correo no es válido.") @Size(max = 120) String correo,
            @Size(max = 300) String direccion,
            /** Ubicación habitual en el mapa; las dos vacías la quitan. */
            Double lat,
            Double lng) {
    }

    public record CambioContrasena(@NotBlank String actual, @NotBlank String nueva) {
    }

    public record SesionDto(String token, Instant expira, ClienteDto cliente) {
    }

    @POST
    @Path("/registro")
    @PermitAll
    public Response registrar(@Valid @NotNull Registro r) {
        limites.revisarRegistro(mx.sierrasurenlinea.plataforma.comun.IpCliente.de(peticion));
        String telefono = Cliente.normalizarTelefono(r.telefono());
        if (telefono == null) {
            throw Errores.de(Status.BAD_REQUEST, "El teléfono debe tener 10 dígitos.");
        }
        Contrasenas.validarNueva(r.contrasena());
        Cliente c = QuarkusTransaction.requiringNew().call(() -> {
            Cliente existente = Cliente.porTelefono(telefono).orElse(null);
            if (existente != null && (existente.tieneContrasena() || !existente.activo)) {
                throw Errores.de(Status.CONFLICT, "Ya hay una cuenta con ese teléfono. Inicia sesión.");
            }
            if (existente != null) {
                // Llegó antes por WhatsApp (sin contraseña): completa su cuenta y conserva su historial.
                existente.nombre = r.nombre().trim();
                existente.correo = limpio(r.correo());
                existente.contrasenaHash = Contrasenas.cifrar(r.contrasena());
                existente.privacidadAceptada = Instant.now();
                existente.privacidadVersion = VERSION_PRIVACIDAD;
                aceptar(existente, r);
                existente.ultimoAcceso = Instant.now();
                mx.sierrasurenlinea.plataforma.historial.Bitacora.anotar(existente, null, mx.sierrasurenlinea.plataforma.historial.Bitacora.CLIENTE, existente.id,
                        "Creó su contraseña (ya era cliente por WhatsApp)", null);
                return existente;
            }
            Cliente n = new Cliente();
            n.nombre = r.nombre().trim();
            n.telefono = telefono;
            n.correo = limpio(r.correo());
            n.contrasenaHash = Contrasenas.cifrar(r.contrasena());
            n.privacidadAceptada = Instant.now();
            n.privacidadVersion = VERSION_PRIVACIDAD;
            aceptar(n, r);
            n.creado = Instant.now();
            n.ultimoAcceso = n.creado;
            n.persist();
            mx.sierrasurenlinea.plataforma.historial.Bitacora.anotar(n, null, mx.sierrasurenlinea.plataforma.historial.Bitacora.CLIENTE, n.id, "Creó su cuenta",
                    "Aceptó aviso de privacidad " + VERSION_PRIVACIDAD + " y términos " + VERSION_TERMINOS
                            + (n.aceptaPromociones ? "; aceptó recibir promociones" : ""));
            return n;
        });
        return Response.status(Status.CREATED).entity(sesionDe(c)).build();
    }

    @POST
    @Path("/entrar")
    @PermitAll
    public SesionDto entrar(@Valid @NotNull Entrar e) {
        limites.revisarEntrada(mx.sierrasurenlinea.plataforma.comun.IpCliente.de(peticion));
        String telefono = Cliente.normalizarTelefono(e.telefono());
        record Intento(Cliente cliente, long minutosBloqueo) {
        }
        Intento i = QuarkusTransaction.requiringNew().call(() -> {
            Cliente c = telefono == null ? null : Cliente.porTelefono(telefono).orElse(null);
            if (c == null || !c.activo) {
                Contrasenas.coincide(e.contrasena(), HASH_SIMULADO);
                return new Intento(null, 0);
            }
            Instant ahora = Instant.now();
            if (c.bloqueadoHasta != null && c.bloqueadoHasta.isAfter(ahora)) {
                return new Intento(null, Math.max(1, Duration.between(ahora, c.bloqueadoHasta).toMinutes() + 1));
            }
            if (!Contrasenas.coincide(e.contrasena(), c.contrasenaHash)) {
                c.intentosFallidos++;
                if (c.intentosFallidos >= INTENTOS_MAXIMOS) {
                    c.intentosFallidos = 0;
                    c.bloqueadoHasta = ahora.plus(ESPERA);
                    return new Intento(null, ESPERA.toMinutes());
                }
                return new Intento(null, 0);
            }
            c.intentosFallidos = 0;
            c.bloqueadoHasta = null;
            c.ultimoAcceso = ahora;
            mx.sierrasurenlinea.plataforma.historial.Bitacora.anotar(c, null, mx.sierrasurenlinea.plataforma.historial.Bitacora.CLIENTE, c.id, "Inició sesión", null);
            return new Intento(c, 0);
        });
        if (i.minutosBloqueo() > 0) {
            throw Errores.de(429, "Demasiados intentos. Vuelve a intentar en " + i.minutosBloqueo() + " minutos.");
        }
        if (i.cliente() == null) {
            throw Errores.de(Status.UNAUTHORIZED, "Teléfono o contraseña incorrectos.");
        }
        return sesionDe(i.cliente());
    }

    public record Acceso(@NotBlank String token) {
    }

    /**
     * Entrar con el enlace de un solo uso que manda la recepcionista por WhatsApp (sin contraseña).
     * Da la misma sesión que {@link #entrar}.
     */
    @POST
    @Path("/acceso")
    @PermitAll
    public SesionDto acceso(@Valid @NotNull Acceso a) {
        limites.revisarEntrada(mx.sierrasurenlinea.plataforma.comun.IpCliente.de(peticion));
        Cliente c = QuarkusTransaction.requiringNew().call(() -> {
            Cliente x = enlaces.usar(a.token()).orElse(null);
            if (x != null) {
                mx.sierrasurenlinea.plataforma.historial.Bitacora.anotar(x, null, mx.sierrasurenlinea.plataforma.historial.Bitacora.CLIENTE, x.id,
                        "Entró con un enlace de WhatsApp", null);
            }
            return x;
        });
        if (c == null) {
            throw Errores.de(Status.GONE, "Este enlace ya no es válido (caduca a los 15 minutos y sirve una sola vez). "
                    + "Pídele otro a la recepcionista por WhatsApp.");
        }
        return sesionDe(c);
    }

    @GET
    @Path("/yo")
    @RolesAllowed(SesionCliente.ROL)
    public ClienteDto yo() {
        return ClienteDto.de(sesion.cliente());
    }

    @PUT
    @Path("/yo")
    @RolesAllowed(SesionCliente.ROL)
    @Transactional
    public ClienteDto editar(@Valid @NotNull Edicion e) {
        Cliente c = sesion.cliente();
        c.nombre = e.nombre().trim();
        c.correo = limpio(e.correo());
        c.direccion = limpio(e.direccion());
        mx.sierrasurenlinea.plataforma.comun.Ubicacion u = mx.sierrasurenlinea.plataforma.comun.Ubicacion.de(e.lat(), e.lng());
        c.lat = u == null ? null : u.lat();
        c.lng = u == null ? null : u.lng();
        mx.sierrasurenlinea.plataforma.historial.Bitacora.anotar(c, null, mx.sierrasurenlinea.plataforma.historial.Bitacora.CLIENTE, c.id, "Actualizó sus datos", null);
        return ClienteDto.de(c);
    }

    public record Avatar(@jakarta.validation.constraints.Size(max = 500) String avatar) {
    }

    public record SolicitudFoto(String tipo, Long bytes) {
    }

    /** Mi avatar: un dibujo del sitio, mi foto de perfil o null (iniciales). */
    @PUT
    @Path("/yo/avatar")
    @RolesAllowed(SesionCliente.ROL)
    @Transactional
    public ClienteDto cambiarAvatar(@Valid @NotNull Avatar a) {
        Cliente c = sesion.cliente();
        String carpeta = mx.sierrasurenlinea.plataforma.fotos.Avatares.carpetaDeCliente(c.id);
        String antes = c.avatar;
        c.avatar = avatares.validar(a.avatar(), carpeta);
        avatares.borrarAnterior(antes, c.avatar, carpeta);
        return ClienteDto.de(c);
    }

    /** Permiso para subir mi foto de perfil (luego se guarda con PUT /yo/avatar). */
    @POST
    @Path("/yo/foto")
    @RolesAllowed(SesionCliente.ROL)
    public mx.sierrasurenlinea.plataforma.fotos.Avatares.PermisoFoto pedirFoto(@NotNull SolicitudFoto s) {
        return avatares.permiso(mx.sierrasurenlinea.plataforma.fotos.Avatares.carpetaDeCliente(sesion.cliente().id), s.tipo(), s.bytes());
    }

    @PUT
    @Path("/contrasena")
    @RolesAllowed(SesionCliente.ROL)
    @Transactional
    public void cambiarContrasena(@Valid @NotNull CambioContrasena c) {
        Cliente cl = sesion.cliente();
        if (!Contrasenas.coincide(c.actual(), cl.contrasenaHash)) {
            throw Errores.de(Status.BAD_REQUEST, "La contraseña actual no es correcta.");
        }
        Contrasenas.validarNueva(c.nueva());
        cl.contrasenaHash = Contrasenas.cifrar(c.nueva());
        mx.sierrasurenlinea.plataforma.historial.Bitacora.anotar(cl, null, mx.sierrasurenlinea.plataforma.historial.Bitacora.CLIENTE, cl.id, "Cambió su contraseña", null);
    }

    private static SesionDto sesionDe(Cliente c) {
        Instant expira = Instant.now().plus(DURACION_SESION);
        String token = Jwt.issuer("sierrasurenlinea")
                .subject(SesionCliente.PREFIJO + c.id)
                .upn("cliente:" + c.telefono)
                .groups(Set.of(SesionCliente.ROL))
                .issuedAt(Instant.now())
                .expiresAt(expira)
                .sign();
        return new SesionDto(token, expira, ClienteDto.de(c));
    }

    /** Términos aceptados con fecha y versión; promociones solo si marcó su casilla. */
    private static void aceptar(Cliente c, Registro r) {
        c.terminosAceptados = Instant.now();
        c.terminosVersion = VERSION_TERMINOS;
        c.aceptaPromociones = r.aceptaPromociones();
        c.promocionesCambio = r.aceptaPromociones() ? c.terminosAceptados : null;
    }

    static String limpio(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
