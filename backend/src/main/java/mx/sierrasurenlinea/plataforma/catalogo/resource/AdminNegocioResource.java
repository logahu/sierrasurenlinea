package mx.sierrasurenlinea.plataforma.catalogo.resource;

import jakarta.validation.constraints.Email;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.POST;
import mx.sierrasurenlinea.plataforma.catalogo.AltaDeNegocios;
import mx.sierrasurenlinea.plataforma.comun.Telefonos;
import mx.sierrasurenlinea.plataforma.catalogo.DuracionDeCita;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.catalogo.dto.NegocioAdminDto;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import io.quarkus.panache.common.Sort;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Giro;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.historial.Cambios;
import mx.sierrasurenlinea.plataforma.catalogo.model.Producto;
import mx.sierrasurenlinea.plataforma.catalogo.model.TipoNegocio;
import mx.sierrasurenlinea.plataforma.catalogo.model.VideosYoutube;
import mx.sierrasurenlinea.plataforma.fotos.ImagenesPermitidas;

import java.util.List;

/**
 * Datos de cada negocio desde el panel. El dueño los ve y edita todos, da de alta negocios y
 * prende o apaga sus módulos; el encargado, solo el suyo y sin poder cambiar nombre, color ni ocultarlo.
 */
@Path("/api/admin/negocios")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed({Rol.DUENO, Rol.ENCARGADO})
public class AdminNegocioResource {

    @Inject
    DuracionDeCita duracionDeCita;

    @Inject
    SesionActual sesion;

    @Inject
    ImagenesPermitidas imagenes;

    @Inject
    AltaDeNegocios alta;

    /**
     * Lo que se puede cambiar. {@code nombre}, {@code colorPrimario} y {@code visible} solo
     * los aplica el dueño; si los manda un encargado se ignoran.
     */
    public record NegocioEdicion(
            @NotBlank(message = "El nombre es obligatorio.") @Size(max = 80) String nombre,
            @Size(max = 140) String eslogan,
            @Size(max = 600) String descripcion,
            @NotBlank(message = "El WhatsApp es obligatorio.") String whatsapp,
            @Size(max = 30) String telefono,
            @Size(max = 200) String direccion,
            @Size(max = 120) String horario,
            /** null = no cambia. */
            Boolean atencionEnLocal,
            @Size(max = 100) String colonia,
            @Size(max = 200) String referencias,
            /** Pin del mapa; los dos vacíos lo quitan. */
            Double lat,
            Double lng,
            /** Perfil de Google Maps y enlace para reseñas; vacíos los quitan. */
            String googleMapsUrl,
            String googleResenasUrl,
            /** Videos de YouTube: null = no cambian; vacío quita. Fragmento en segundos (hasta 30). */
            String videoPresentacion,
            Integer videoInicio,
            Integer videoFin,
            java.util.List<String> videosProceso,
            /** Instagram (usuario o enlace), página de Facebook y videos de Instagram: null = no cambian; vacío quita. */
            String instagram,
            String facebook,
            java.util.List<String> videosInstagram,
            @Pattern(regexp = "#[0-9a-fA-F]{6}", message = "El color va en formato #rrggbb.") String colorPrimario,
            /** Compatibilidad: true = PUBLICO, false = OCULTO. Mejor usar {@code estado}. */
            Boolean visible,
            /** PUBLICO, PRUEBAS u OCULTO. */
            String estado,
            @Min(value = 0, message = "El tope no puede ser negativo.")
            @Max(value = 100000, message = "El tope es demasiado alto.") Integer topeAdelanto,
            /** Foto de portada subida con /fotos o una de ejemplo; vacío = no cambia. */
            String portadaUrl,
            /** Slug del giro (su calle en la portada); solo el dueño; vacío = no cambia. */
            String giro) {
    }

    @GET
    public List<NegocioAdminDto> listar() {
        Usuario u = sesion.usuario();
        List<Negocio> negocios = u.esDueno()
                ? Negocio.listAll(Sort.by("orden"))
                : List.of(u.negocio);
        return negocios.stream().map(this::aDto).toList();
    }

    /** Alta de un negocio (nace «en pruebas»); el encargado es opcional. */
    public record AltaNegocio(
            @NotBlank(message = "El nombre es obligatorio.") @Size(max = 80) String nombre,
            /** Dirección web; vacía = se sugiere a partir del nombre. */
            @Size(max = 60) String slug,
            @NotBlank(message = "Elige el giro del negocio.") String giro,
            /** VENTA, RENTA o SERVICIO; vacío = VENTA. Lo reemplaza forma, si viene. */
            String tipo,
            /** COMPRA, RENTA, CITA, COTIZA, INFORMES o SERVICIO (FormaDeAtencion). */
            String forma,
            @NotBlank(message = "El WhatsApp es obligatorio.") String whatsapp,
            String colorPrimario,
            /** agenda, whatsapp, taxis. */
            List<String> modulos,
            @Valid EncargadoNuevo encargado) {
    }

    public record EncargadoNuevo(
            @Size(max = 80) String nombre,
            String telefono,
            @Email(message = "El correo del encargado no es válido.") @Size(max = 120) String correo,
            String contrasena) {
    }

    @POST
    @RolesAllowed(Rol.DUENO)
    @Transactional
    public Response crear(@Valid @NotNull AltaNegocio a) {
        EncargadoNuevo e = a.encargado();
        Negocio n = alta.crear(new AltaDeNegocios.Alta(a.nombre(), a.slug(), a.giro(), a.tipo(), a.whatsapp(),
                a.colorPrimario(), a.modulos(),
                e == null ? null : new AltaDeNegocios.EncargadoNuevo(e.nombre(), e.telefono(), e.correo(), e.contrasena()),
                a.forma()), sesion.usuario());
        return Response.status(Status.CREATED).entity(aDto(n)).build();
    }

    public record CambioModulo(boolean activo) {
    }

    @PUT
    @Path("/{slug}/modulos/{modulo}")
    @RolesAllowed(Rol.DUENO)
    @Transactional
    public NegocioAdminDto cambiarModulo(@PathParam("slug") String slug, @PathParam("modulo") String modulo,
                                         @NotNull CambioModulo c) {
        Negocio n = sesion.negocioEditable(slug);
        alta.cambiarModulo(n, modulo, c.activo(), sesion.usuario());
        return aDto(n);
    }

    public record CambioForma(@NotBlank(message = "Elige cómo lo contactan sus clientes.") String forma) {
    }

    @PUT
    @Path("/{slug}/forma")
    @RolesAllowed(Rol.DUENO)
    @Transactional
    public NegocioAdminDto cambiarForma(@PathParam("slug") String slug, @Valid @NotNull CambioForma c) {
        Negocio n = sesion.negocioEditable(slug);
        alta.cambiarForma(n, c.forma(), sesion.usuario());
        return aDto(n);
    }

    @GET
    @Path("/{slug}")
    public NegocioAdminDto obtener(@PathParam("slug") String slug) {
        return aDto(sesion.negocioEditable(slug));
    }

    @PUT
    @Path("/{slug}")
    @Transactional
    public NegocioAdminDto guardar(@PathParam("slug") String slug, @Valid @NotNull NegocioEdicion e) {
        Negocio n = sesion.negocioEditable(slug);
        Cambios c = new Cambios();
        String nombre = n.nombre, eslogan = n.eslogan, descripcion = n.descripcion, whatsapp = n.whatsapp,
                telefono = n.telefono, direccion = n.direccion, horario = n.horario, portadaAntes = n.portadaUrl,
                color = n.colorPrimario;
        Integer tope = n.topeAdelanto;
        String estado = n.estado;
        String giro = n.giro == null ? null : n.giro.nombre;
        n.eslogan = limpio(e.eslogan());
        n.descripcion = limpio(e.descripcion());
        n.whatsapp = Telefonos.whatsapp(e.whatsapp());
        n.telefono = limpio(e.telefono());
        n.direccion = limpio(e.direccion());
        n.horario = limpio(e.horario());
        boolean local = n.atencionEnLocal;
        String colonia = n.colonia, referencias = n.referencias;
        java.math.BigDecimal lat = n.lat, lng = n.lng;
        if (e.atencionEnLocal() != null) {
            n.atencionEnLocal = e.atencionEnLocal();
        }
        n.colonia = limpio(e.colonia());
        n.referencias = limpio(e.referencias());
        mx.sierrasurenlinea.plataforma.comun.Ubicacion u = mx.sierrasurenlinea.plataforma.comun.Ubicacion.de(e.lat(), e.lng());
        n.lat = u == null ? null : u.lat();
        n.lng = u == null ? null : u.lng();
        String mapsAntes = n.googleMapsUrl, resenasAntes = n.googleResenasUrl;
        n.googleMapsUrl = mx.sierrasurenlinea.plataforma.catalogo.model.EnlacesGoogle.validar(e.googleMapsUrl(), "Enlace de Google Maps");
        n.googleResenasUrl = mx.sierrasurenlinea.plataforma.catalogo.model.EnlacesGoogle.validar(e.googleResenasUrl(), "Enlace para reseñas");
        String videoAntes = n.videoPresentacion, procesoAntes = n.videosProceso;
        String fragmentoAntes = fragmento(n.videoInicio, n.videoFin);
        if (e.videoPresentacion() != null) {
            n.videoPresentacion = VideosYoutube.id(e.videoPresentacion(), "Video de presentación");
            VideosYoutube.validarFragmento(e.videoInicio(), e.videoFin());
            n.videoInicio = e.videoFin() == null ? null : (e.videoInicio() == null ? 0 : e.videoInicio());
            n.videoFin = e.videoFin();
        }
        if (e.videosProceso() != null) {
            n.videosProceso = VideosYoutube.lista(e.videosProceso());
        }
        String instagramAntes = n.instagram, facebookAntes = n.facebook, videosIgAntes = n.videosInstagram;
        if (e.instagram() != null) {
            n.instagram = mx.sierrasurenlinea.plataforma.catalogo.model.RedesSociales.instagram(e.instagram());
        }
        if (e.facebook() != null) {
            n.facebook = mx.sierrasurenlinea.plataforma.catalogo.model.RedesSociales.facebook(e.facebook());
        }
        if (e.videosInstagram() != null) {
            n.videosInstagram = mx.sierrasurenlinea.plataforma.catalogo.model.RedesSociales.videos(e.videosInstagram());
        }
        String portada = imagenes.validar(n, e.portadaUrl());
        if (portada != null) {
            n.portadaUrl = portada;
        }
        if (n.tipo == TipoNegocio.SERVICIO && e.topeAdelanto() != null) {
            n.topeAdelanto = e.topeAdelanto();
        }
        if (sesion.usuario().esDueno()) {
            n.nombre = e.nombre().trim();
            if (e.colorPrimario() != null) {
                n.colorPrimario = e.colorPrimario().toLowerCase();
            }
            if (e.giro() != null && !e.giro().isBlank()) {
                n.giro = Giro.porSlug(e.giro().trim())
                        .orElseThrow(() -> Errores.de(Status.BAD_REQUEST, "No existe ese giro."));
            }
            if (e.estado() != null && !e.estado().isBlank()) {
                n.estado = estadoValido(e.estado());
            } else if (e.visible() != null) {
                n.estado = e.visible() ? Negocio.PUBLICO : Negocio.OCULTO;
            }
        }
        c.campo("Nombre", nombre, n.nombre).campo("Eslogan", eslogan, n.eslogan).largo("Descripción", descripcion, n.descripcion)
                .campo("WhatsApp", whatsapp, n.whatsapp).campo("Teléfono", telefono, n.telefono)
                .campo("Dirección", direccion, n.direccion).campo("Horario", horario, n.horario)
                .campo("Atención", local ? "Con local" : "Solo en línea", n.atencionEnLocal ? "Con local" : "Solo en línea")
                .campo("Colonia", colonia, n.colonia).campo("Referencias", referencias, n.referencias)
                .campo("Mapa", lat == null ? null : lat + ", " + lng, n.lat == null ? null : n.lat + ", " + n.lng)
                .largo("Portada", portadaAntes, n.portadaUrl).campo("Color", color, n.colorPrimario)
                .campo("Tope de adelanto", tope, n.topeAdelanto).campo("Visibilidad", nombreEstado(estado), nombreEstado(n.estado))
                .campo("Giro", giro, n.giro == null ? null : n.giro.nombre)
                .campo("Google Maps", mapsAntes, n.googleMapsUrl).campo("Reseñas de Google", resenasAntes, n.googleResenasUrl)
                .campo("Video de presentación", videoAntes, n.videoPresentacion)
                .campo("Fragmento del video", fragmentoAntes, fragmento(n.videoInicio, n.videoFin))
                .campo("Videos de «Así trabajamos»", procesoAntes, n.videosProceso)
                .campo("Instagram", instagramAntes, n.instagram).campo("Facebook", facebookAntes, n.facebook)
                .campo("Videos de Instagram", videosIgAntes, n.videosInstagram);
        if (c.hay()) {
            Bitacora.anotar(sesion.usuario(), n, Bitacora.NEGOCIO, n.id, "Editó los datos de " + n.nombre, c.toString());
        }
        return aDto(n);
    }

    /** Fotos del carrusel de su página, en orden; lista vacía lo quita. */
    public record Galeria(
            @NotNull @Size(max = Negocio.MAX_GALERIA, message = "El carrusel puede tener hasta 12 fotos.") List<String> fotos) {
    }

    @PUT
    @Path("/{slug}/galeria")
    @Transactional
    public NegocioAdminDto guardarGaleria(@PathParam("slug") String slug, @Valid @NotNull Galeria g) {
        Negocio n = sesion.negocioEditable(slug);
        String antes = n.galeria;
        List<String> fotos = g.fotos().stream()
                .map(foto -> imagenes.validar(n, foto))
                .filter(java.util.Objects::nonNull)
                .distinct()
                .toList();
        n.galeria = fotos.isEmpty() ? null : String.join("|", fotos);
        Cambios c = new Cambios().largo("Carrusel de fotos", antes, n.galeria);
        if (c.hay()) {
            Bitacora.anotar(sesion.usuario(), n, Bitacora.NEGOCIO, n.id, "Cambió el carrusel de fotos de " + n.nombre, c.toString());
        }
        return aDto(n);
    }

    public record Visibilidad(boolean visible) {
    }

    /** Mostrar u ocultar un negocio solo dentro de la app de Google Play. Solo el dueño. */
    @PUT
    @Path("/{slug}/visible-app")
    @RolesAllowed(Rol.DUENO)
    @Transactional
    public NegocioAdminDto cambiarVisibleApp(@PathParam("slug") String slug, @NotNull Visibilidad v) {
        Negocio n = sesion.negocioEditable(slug);
        if (n.visibleApp != v.visible()) {
            Bitacora.anotar(sesion.usuario(), n, Bitacora.NEGOCIO, n.id,
                    (v.visible() ? "Mostró " : "Ocultó ") + n.nombre + " en la app", null);
        }
        n.visibleApp = v.visible();
        return aDto(n);
    }

    /** Compatibilidad: true = público, false = oculto. Mejor usar /estado. */
    @PUT
    @Path("/{slug}/visible")
    @RolesAllowed(Rol.DUENO)
    @Transactional
    public NegocioAdminDto cambiarVisible(@PathParam("slug") String slug, @NotNull Visibilidad v) {
        return cambiarEstado(slug, new Estado(v.visible() ? Negocio.PUBLICO : Negocio.OCULTO));
    }

    public record Estado(@NotBlank String estado) {
    }

    /** Público, en pruebas (solo probadores) u oculto. Solo el administrador. */
    @PUT
    @Path("/{slug}/estado")
    @RolesAllowed(Rol.DUENO)
    @Transactional
    public NegocioAdminDto cambiarEstado(@PathParam("slug") String slug, @NotNull Estado e) {
        Negocio n = sesion.negocioEditable(slug);
        String nuevo = estadoValido(e.estado());
        if (!nuevo.equals(n.estado)) {
            Bitacora.anotar(sesion.usuario(), n, Bitacora.NEGOCIO, n.id,
                    "Cambió la visibilidad de " + n.nombre + ": " + nombreEstado(n.estado) + " → " + nombreEstado(nuevo), null);
        }
        n.estado = nuevo;
        return aDto(n);
    }

    private static String estadoValido(String estado) {
        String e = estado == null ? "" : estado.trim().toUpperCase();
        if (!Negocio.ESTADOS.contains(e)) {
            throw Errores.de(Status.BAD_REQUEST, "La visibilidad debe ser pública, en pruebas u oculta.");
        }
        return e;
    }

    static String nombreEstado(String estado) {
        return switch (estado) {
            case Negocio.PUBLICO -> "público";
            case Negocio.PRUEBAS -> "en pruebas";
            default -> "oculto";
        };
    }

    private NegocioAdminDto aDto(Negocio n) {
        long activos = Producto.count("disponible = true and categoria.negocio = ?1", n);
        String encargado = Usuario.encargadoDe(n).map(u -> u.nombre).orElse(null);
        return NegocioAdminDto.de(n, activos, encargado, duracionDeCita.minutos(n));
    }

    /** Texto sin espacios de más; vacío se guarda como nulo. */
    static String limpio(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    private static String fragmento(Integer inicio, Integer fin) {
        return fin == null ? null : (inicio == null ? 0 : inicio) + "–" + fin + " s";
    }
}
