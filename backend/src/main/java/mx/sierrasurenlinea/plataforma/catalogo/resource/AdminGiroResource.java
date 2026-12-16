package mx.sierrasurenlinea.plataforma.catalogo.resource;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Giro;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Rol;
import mx.sierrasurenlinea.plataforma.seguridad.SesionActual;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Los giros de la portada desde el panel: agregar, renombrar, cambiar el ícono, ordenar y eliminar.
 * La dirección (slug) no cambia porque va en los enlaces (/giro/flores). Un giro con negocios no se
 * elimina: primero se mueven sus negocios a otro.
 */
@Path("/api/admin/giros")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
@RolesAllowed(Rol.DUENO)
public class AdminGiroResource {

    @Inject
    SesionActual sesion;

    /** negocios: todos los que lo usan, en cualquier estado; nombres: cuáles (para saber a quién mover). */
    public record GiroAdmin(String slug, String nombre, String icono, int orden, long negocios, List<String> nombres) {
    }

    public record Catalogo(List<GiroAdmin> giros, List<String> iconos) {
    }

    public record Datos(
            @NotBlank(message = "Escribe el nombre.") @Size(max = 60, message = "El nombre es muy largo (máx. 60).") String nombre,
            @NotBlank(message = "Elige el ícono.") String icono,
            /** Solo al crear; vacía = se arma con el nombre. */ @Size(max = 40) String slug) {
    }

    /** Lista de direcciones en el orden nuevo (todas). */
    public record Orden(@NotNull List<String> slugs) {
    }

    @GET
    public Catalogo listar() {
        Map<Long, List<String>> porGiro = Negocio.<Negocio>find("select n from Negocio n join fetch n.giro order by n.nombre")
                .list().stream()
                .collect(Collectors.groupingBy(n -> n.giro.id, Collectors.mapping(n -> n.nombre, Collectors.toList())));
        List<GiroAdmin> giros = Giro.enOrden().stream().map(g -> {
            List<String> nombres = porGiro.getOrDefault(g.id, List.of());
            return new GiroAdmin(g.slug, g.nombre, g.icono, g.orden, nombres.size(), nombres);
        }).toList();
        return new Catalogo(giros, Giro.ICONOS);
    }

    @POST
    @Transactional
    public Response crear(@Valid @NotNull Datos d) {
        String nombre = limpio(d.nombre());
        exigirIcono(d.icono());
        String slug = d.slug() == null || d.slug().isBlank() ? direccionDe(nombre) : d.slug().trim();
        if (!slug.matches("[a-z0-9]+(-[a-z0-9]+)*") || slug.length() < 3) {
            throw Errores.de(Status.BAD_REQUEST, "La dirección va en minúsculas, con letras, números y guiones (de 3 a 40).");
        }
        if (Giro.porSlug(slug).isPresent()) {
            throw Errores.de(Status.CONFLICT, "Ya hay un giro con la dirección «" + slug + "».");
        }
        exigirNombreLibre(nombre, null);
        Giro g = new Giro();
        g.slug = slug;
        g.nombre = nombre;
        g.icono = d.icono();
        g.orden = Giro.enOrden().stream().mapToInt(x -> x.orden).max().orElse(0) + 1;
        g.persist();
        Bitacora.anotar(sesion.usuario(), null, Bitacora.GIRO, g.id, "Agregó el giro «" + g.nombre + "»", "/giro/" + g.slug);
        return Response.status(Status.CREATED).entity(dto(g)).build();
    }

    @PUT
    @Path("/{slug}")
    @Transactional
    public GiroAdmin editar(@PathParam("slug") String slug, @Valid @NotNull Datos d) {
        Giro g = buscar(slug);
        String nombre = limpio(d.nombre());
        exigirIcono(d.icono());
        exigirNombreLibre(nombre, g.id);
        String antes = g.nombre;
        g.nombre = nombre;
        g.icono = d.icono();
        Bitacora.anotar(sesion.usuario(), null, Bitacora.GIRO, g.id,
                antes.equals(nombre) ? "Editó el giro «" + nombre + "»" : "Cambió el giro «" + antes + "» a «" + nombre + "»",
                "ícono " + g.icono);
        return dto(g);
    }

    /** Orden de la portada: la lista debe traer todos los giros, cada uno una vez. */
    @PUT
    @Path("/orden")
    @Transactional
    public Catalogo ordenar(@Valid @NotNull Orden o) {
        List<Giro> todos = Giro.enOrden();
        List<String> pedidos = new ArrayList<>(o.slugs());
        if (pedidos.size() != todos.size() || pedidos.stream().distinct().count() != todos.size()
                || !todos.stream().map(g -> g.slug).allMatch(pedidos::contains)) {
            throw Errores.de(Status.BAD_REQUEST, "El orden debe traer todos los giros una sola vez. Recarga la página.");
        }
        for (Giro g : todos) {
            g.orden = pedidos.indexOf(g.slug) + 1;
        }
        Bitacora.anotar(sesion.usuario(), null, Bitacora.GIRO, null, "Cambió el orden de los giros", String.join(", ", pedidos));
        return listar();
    }

    @DELETE
    @Path("/{slug}")
    @Transactional
    public Response eliminar(@PathParam("slug") String slug) {
        Giro g = buscar(slug);
        List<String> negocios = Negocio.<Negocio>list("giro = ?1 order by nombre", g).stream().map(n -> n.nombre).toList();
        if (!negocios.isEmpty()) {
            throw Errores.de(Status.CONFLICT, "«" + g.nombre + "» tiene " + (negocios.size() == 1 ? "1 negocio" : negocios.size() + " negocios")
                    + " (" + String.join(", ", negocios) + "). Muévelos a otro giro antes de eliminarlo.");
        }
        Bitacora.anotar(sesion.usuario(), null, Bitacora.GIRO, g.id, "Eliminó el giro «" + g.nombre + "»", "/giro/" + g.slug);
        g.delete();
        return Response.noContent().build();
    }

    private static Giro buscar(String slug) {
        return Giro.porSlug(slug).orElseThrow(() -> Errores.de(Status.NOT_FOUND, "Ese giro ya no existe."));
    }

    private static void exigirIcono(String icono) {
        if (!Giro.ICONOS.contains(icono)) {
            throw Errores.de(Status.BAD_REQUEST, "Elige un ícono de la lista.");
        }
    }

    private static void exigirNombreLibre(String nombre, Long mismo) {
        boolean repetido = Giro.enOrden().stream()
                .anyMatch(g -> !g.id.equals(mismo) && direccionDe(g.nombre).equals(direccionDe(nombre)));
        if (repetido) {
            throw Errores.de(Status.CONFLICT, "Ya hay un giro con ese nombre.");
        }
    }

    private static String limpio(String s) {
        return s.trim().replaceAll("\\s+", " ");
    }

    /** «Servicios educativos» → «servicios-educativos». */
    static String direccionDe(String nombre) {
        String sinAcentos = Normalizer.normalize(nombre, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String d = sinAcentos.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return d.length() > 40 ? d.substring(0, 40).replaceAll("-$", "") : d;
    }

    private static GiroAdmin dto(Giro g) {
        List<String> nombres = Negocio.<Negocio>list("giro = ?1 order by nombre", g).stream().map(n -> n.nombre).toList();
        return new GiroAdmin(g.slug, g.nombre, g.icono, g.orden, nombres.size(), nombres);
    }
}
