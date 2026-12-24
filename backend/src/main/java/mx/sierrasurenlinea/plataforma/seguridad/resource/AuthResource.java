package mx.sierrasurenlinea.plataforma.seguridad.resource;

import mx.sierrasurenlinea.plataforma.seguridad.AltaDeUsuarios;
import mx.sierrasurenlinea.plataforma.seguridad.Contrasenas;
import mx.sierrasurenlinea.plataforma.seguridad.Jwts;
import mx.sierrasurenlinea.plataforma.seguridad.LimitesAcceso;
import mx.sierrasurenlinea.plataforma.comun.IpCliente;
import io.vertx.core.http.HttpServerRequest;
import jakarta.ws.rs.core.Context;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;
import mx.sierrasurenlinea.plataforma.seguridad.UsuarioDto;

import mx.sierrasurenlinea.plataforma.comun.Errores;

import mx.sierrasurenlinea.plataforma.fotos.Avatares;

import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import io.quarkus.elytron.security.common.BcryptUtil;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.security.Authenticated;
import io.smallrye.jwt.build.Jwt;
import jakarta.annotation.security.PermitAll;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response.Status;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

/** Entrada al panel: teléfono (o correo) y contraseña a cambio de un token que dura 8 horas. */
@Path("/api/auth")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AuthResource {

    @Inject
    LimitesAcceso limites;

    @Context
    HttpServerRequest peticion;


    @Inject
    mx.sierrasurenlinea.plataforma.fotos.Avatares avatares;

    static final Duration DURACION_SESION = Duration.ofHours(8);
    static final int INTENTOS_MAXIMOS = 5;
    static final Duration ESPERA_TRAS_BLOQUEO = Duration.ofMinutes(15);

    /** Para tardar lo mismo cuando el correo no existe y no delatar qué correos sí existen. */
    private static final String HASH_SIMULADO = BcryptUtil.bcryptHash("no-es-una-contrasena-real");

    @Inject
    SesionActual sesion;

    /** {@code correo}: el teléfono (10 dígitos) o el correo, lo que la persona escriba. */
    public record EntrarRequest(@NotBlank String correo, @NotBlank String contrasena) {
    }

    public record SesionDto(String token, Instant expira, UsuarioDto usuario) {
    }

    public record CambioContrasena(@NotBlank String actual, @NotBlank String nueva) {
    }

    private enum Estado { OK, FALLIDO, BLOQUEADO }

    /** {@code sesionId}: solo para roles con sesión única (chofer); va en el claim {@code sid}. */
    private record Intento(Estado estado, UsuarioDto usuario, long minutos, String sesionId) {
    }

    @POST
    @Path("/entrar")
    @PermitAll
    public SesionDto entrar(@Valid @NotNull EntrarRequest req) {
        limites.revisarEntrada(IpCliente.de(peticion));
        // El conteo de intentos se guarda en su propia transacción: si se lanzara el
        // error dentro de ella, la base desharía también el conteo.
        Intento intento = QuarkusTransaction.requiringNew().call(() -> intentar(req.correo(), req.contrasena(), esAppChofer()));
        if (intento.estado() == Estado.BLOQUEADO) {
            throw Errores.de(429, "Demasiados intentos. Vuelve a intentar en " + intento.minutos()
                    + (intento.minutos() == 1 ? " minuto." : " minutos."));
        }
        if (intento.estado() == Estado.FALLIDO) {
            throw Errores.de(Status.UNAUTHORIZED, "Teléfono, correo o contraseña incorrectos.");
        }
        UsuarioDto u = intento.usuario();
        Instant expira = Instant.now().plus(DURACION_SESION);
        var claims = Jwt.issuer(Jwts.EMISOR)
                .subject(String.valueOf(u.id()))
                .upn(u.correo() != null ? u.correo() : u.telefono())
                .groups(Set.of(u.rol()))
                .issuedAt(Instant.now())
                .expiresAt(expira);
        if (intento.sesionId() != null) {
            claims.claim(SesionActual.CLAIM_SESION, intento.sesionId());
        }
        String token = claims.sign();
        return new SesionDto(token, expira, u);
    }

    /**
     * La app Android se distingue por su User-Agent. Las versiones instaladas antes de este cambio
     * mandan el de OkHttp («okhttp/4…»); ningún navegador lo usa.
     */
    private boolean esAppChofer() {
        String agente = peticion == null ? null : peticion.getHeader("User-Agent");
        return agente != null && (agente.startsWith("SierraSurChofer/") || agente.startsWith("okhttp/"));
    }

    private Intento intentar(String correo, String contrasena, boolean enApp) {
        Usuario u = Usuario.porCorreoOTelefono(correo).orElse(null);
        if (u == null || !u.activo) {
            Contrasenas.coincide(contrasena, HASH_SIMULADO);
            return new Intento(Estado.FALLIDO, null, 0, null);
        }
        Instant ahora = Instant.now();
        if (u.bloqueadoHasta != null && u.bloqueadoHasta.isAfter(ahora)) {
            return new Intento(Estado.BLOQUEADO, null, minutosHasta(ahora, u.bloqueadoHasta), null);
        }
        if (!Contrasenas.coincide(contrasena, u.contrasenaHash)) {
            u.intentosFallidos++;
            if (u.intentosFallidos >= INTENTOS_MAXIMOS) {
                u.intentosFallidos = 0;
                u.bloqueadoHasta = ahora.plus(ESPERA_TRAS_BLOQUEO);
                return new Intento(Estado.BLOQUEADO, null, ESPERA_TRAS_BLOQUEO.toMinutes(), null);
            }
            return new Intento(Estado.FALLIDO, null, 0, null);
        }
        u.intentosFallidos = 0;
        u.bloqueadoHasta = null;
        String sesionId = u.nuevaSesion(enApp);
        return new Intento(Estado.OK, UsuarioDto.de(u), 0, sesionId);
    }

    private static long minutosHasta(Instant ahora, Instant hasta) {
        return Math.max(1, (Duration.between(ahora, hasta).getSeconds() + 59) / 60);
    }

    /** Quién soy: la pantalla lo usa para saber si la sesión guardada sigue sirviendo. */
    @GET
    @Path("/yo")
    @Authenticated
    public UsuarioDto yo() {
        return UsuarioDto.de(sesion.usuario());
    }

    /** Mi perfil: nombre, correo y avatar (el teléfono y el rol los cambia el administrador). */
    public record EdicionPerfil(
            @NotBlank(message = "Escribe tu nombre.") @jakarta.validation.constraints.Size(max = 80) String nombre,
            @jakarta.validation.constraints.Email(message = "El correo no es válido.")
            @jakarta.validation.constraints.Size(max = 120) String correo,
            @jakarta.validation.constraints.Size(max = 500) String avatar) {
    }

    public record SolicitudFoto(String tipo, Long bytes) {
    }

    @PUT
    @Path("/yo")
    @Authenticated
    @Transactional
    public UsuarioDto editarPerfil(@Valid @NotNull EdicionPerfil e) {
        Usuario u = sesion.usuario();
        String carpeta = Avatares.carpetaDeUsuario(u.id);
        String nombre = u.nombre, correo = u.correo, avatar = u.avatar;
        u.nombre = e.nombre().trim();
        u.correo = AltaDeUsuarios.correoLibre(e.correo(), u);
        u.avatar = avatares.validar(e.avatar(), carpeta);
        avatares.borrarAnterior(avatar, u.avatar, carpeta);
        mx.sierrasurenlinea.plataforma.historial.Cambios c = new mx.sierrasurenlinea.plataforma.historial.Cambios().campo("Nombre", nombre, u.nombre)
                .campo("Correo", correo, u.correo).campo("Avatar", avatar == null ? "Iniciales" : "Anterior",
                        u.avatar == null ? "Iniciales" : u.avatar.startsWith("avatar:") ? u.avatar.substring(7) : "Foto");
        if (c.hay()) {
            Bitacora.anotar(u, u.negocio, Bitacora.USUARIO, u.id, "Actualizó su perfil", c.toString());
        }
        return UsuarioDto.de(u);
    }

    /** Permiso para subir mi foto de perfil (luego se guarda con PUT /yo). */
    @POST
    @Path("/yo/foto")
    @Authenticated
    public Avatares.PermisoFoto pedirFoto(@NotNull SolicitudFoto s) {
        return avatares.permiso(Avatares.carpetaDeUsuario(sesion.usuario().id), s.tipo(), s.bytes());
    }

    @PUT
    @Path("/contrasena")
    @Authenticated
    @Transactional
    public void cambiarContrasena(@Valid @NotNull CambioContrasena req) {
        Usuario u = sesion.usuario();
        if (!Contrasenas.coincide(req.actual(), u.contrasenaHash)) {
            throw Errores.de(Status.BAD_REQUEST, "La contraseña actual no es correcta.");
        }
        Contrasenas.validarNueva(req.nueva());
        u.contrasenaHash = Contrasenas.cifrar(req.nueva());
        Bitacora.anotar(u, u.negocio, Bitacora.USUARIO, u.id, "Cambió su contraseña", null);
    }
}
