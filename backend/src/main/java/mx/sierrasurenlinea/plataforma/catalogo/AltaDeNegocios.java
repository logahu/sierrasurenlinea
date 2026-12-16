package mx.sierrasurenlinea.plataforma.catalogo;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.model.Giro;
import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.catalogo.model.FormaDeAtencion;
import mx.sierrasurenlinea.plataforma.catalogo.model.TipoNegocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.comun.Telefonos;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.AltaDeUsuarios;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.text.Normalizer;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Alta de negocios desde el panel (paso 7 del refactor): el negocio nace «en pruebas», con los
 * módulos que se elijan y, si se captura, con su encargado. Ya no hace falta una migración ni un
 * despliegue para dar de alta un cliente.
 */
@ApplicationScoped
public class AltaDeNegocios {

    /** Foto de portada mientras el negocio sube la suya. */
    public static final String PORTADA = "img/portada-nueva.svg";
    /** Color si no se elige otro. */
    public static final String COLOR = "#2f6b4f";
    /**
     * Direcciones que ya usa el sitio ({@code sierrasurenlinea.com.mx/<slug>}); un negocio no puede
     * llamarse igual.
     */
    static final Set<String> RESERVADOS = Set.of("admin", "api", "assets", "ayuda", "conocenos", "consultoria",
            "cosmeticos", "cuenta", "giro", "img", "nuevo", "pago", "panel", "privacidad", "producto",
            "terminos", "tianguis");

    public record EncargadoNuevo(String nombre, String telefono, String correo, String contrasena) {
    }

    /** forma: cómo lo contactan sus clientes (FormaDeAtencion); si falta, se usa tipo (VENTA por omisión). */
    public record Alta(String nombre, String slug, String giro, String tipo, String whatsapp, String colorPrimario,
                       List<String> modulos, EncargadoNuevo encargado, String forma) {
    }

    /** Crea el negocio dentro de la transacción de quien llama. */
    public Negocio crear(Alta a, Usuario quien) {
        String nombre = a.nombre() == null ? "" : a.nombre().trim();
        if (nombre.isEmpty()) {
            throw Errores.de(Status.BAD_REQUEST, "El nombre es obligatorio.");
        }
        Giro giro = Giro.porSlug(a.giro() == null ? "" : a.giro().trim())
                .orElseThrow(() -> Errores.de(Status.BAD_REQUEST, "Elige el giro del negocio."));
        String slug = a.slug() == null || a.slug().isBlank() ? slugLibre(slugDe(nombre)) : slugValido(a.slug());
        Set<String> modulos = modulos(a.modulos());

        Negocio n = new Negocio();
        n.slug = slug;
        n.nombre = nombre;
        if (a.forma() != null && !a.forma().isBlank()) {
            FormaDeAtencion.de(a.forma()).aplicarA(n);
        } else {
            n.tipo = tipo(a.tipo());
        }
        n.giro = giro;
        n.whatsapp = Telefonos.whatsapp(a.whatsapp());
        n.colorPrimario = color(a.colorPrimario());
        n.portadaUrl = PORTADA;
        n.estado = Negocio.PRUEBAS;
        n.atencionEnLocal = true;
        Integer ultimo = Negocio.getEntityManager().createQuery("select max(n.orden) from Negocio n", Integer.class)
                .getSingleResult();
        n.orden = ultimo == null ? 1 : ultimo + 1;
        modulos.forEach(m -> n.cambiarModulo(m, true));
        n.persist();
        Bitacora.anotar(quien, n, Bitacora.NEGOCIO, n.id, "Dio de alta el negocio " + n.nombre,
                "Dirección /" + n.slug + " · giro " + giro.nombre + " · " + FormaDeAtencion.deNegocio(n).nombre() + " · en pruebas"
                        + (modulos.isEmpty() ? "" : " · módulos: " + String.join(", ", modulos)));

        EncargadoNuevo e = a.encargado();
        if (e != null && e.nombre() != null && !e.nombre().isBlank()) {
            Usuario u = AltaDeUsuarios.encargado(n, e.nombre(), e.telefono(), e.correo(), e.contrasena());
            Bitacora.anotar(quien, n, Bitacora.USUARIO, u.id, "Dio de alta a " + u.nombre + " como encargado de " + n.nombre,
                    "Teléfono " + u.telefono + (u.correo == null ? "" : " · " + u.correo));
        }
        return n;
    }

    /**
     * Cambia cómo lo contactan sus clientes. Los mandados y viajes (Encarguitos, taxis) tienen su propio
     * formulario y tarifas por zona: ni se cambian a otra forma ni otra se cambia a ellos.
     */
    public void cambiarForma(Negocio n, String clave, Usuario quien) {
        FormaDeAtencion nueva = FormaDeAtencion.de(clave);
        FormaDeAtencion antes = FormaDeAtencion.deNegocio(n);
        if (nueva == antes) {
            return;
        }
        if (nueva == FormaDeAtencion.SERVICIO || antes == FormaDeAtencion.SERVICIO) {
            throw Errores.de(Status.CONFLICT, "Los mandados y viajes a domicilio usan su propio formulario y tarifas por zona: "
                    + "no se cambian a otra forma (ni al revés). Da de alta otro negocio.");
        }
        nueva.aplicarA(n);
        Bitacora.anotar(quien, n, Bitacora.NEGOCIO, n.id, "Cambió cómo lo contactan los clientes de " + n.nombre,
                antes.nombre() + " → " + nueva.nombre());
    }

    /** Prende o apaga un módulo del negocio y lo anota en la bitácora. */
    public void cambiarModulo(Negocio n, String modulo, boolean activo, Usuario quien) {
        if (!Modulo.TODOS.contains(modulo)) {
            throw Errores.de(Status.BAD_REQUEST, "No existe el módulo «" + modulo + "».");
        }
        if (n.tieneModulo(modulo) == activo) {
            return;
        }
        n.cambiarModulo(modulo, activo);
        Bitacora.anotar(quien, n, Bitacora.NEGOCIO, n.id,
                (activo ? "Prendió" : "Apagó") + " el módulo " + modulo + " de " + n.nombre, null);
    }

    /** Dirección web a partir del nombre: minúsculas, sin acentos, palabras unidas con guion. */
    public static String slugDe(String nombre) {
        String s = Normalizer.normalize(nombre, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-+|-+$)", "");
        if (s.length() > 60) {
            s = s.substring(0, 60).replaceAll("-+$", "");
        }
        return s.length() < 3 ? "negocio" : s;
    }

    /** Valida una dirección escrita a mano. */
    static String slugValido(String slug) {
        String s = slug.trim().toLowerCase(Locale.ROOT);
        if (!s.matches("[a-z0-9]+(-[a-z0-9]+)*") || s.length() < 3 || s.length() > 60) {
            throw Errores.de(Status.BAD_REQUEST,
                    "La dirección va en minúsculas, con letras, números y guiones (de 3 a 60 caracteres).");
        }
        if (RESERVADOS.contains(s)) {
            throw Errores.de(Status.BAD_REQUEST, "La dirección /" + s + " ya la usa el sitio; elige otra.");
        }
        if (Negocio.porSlug(s).isPresent()) {
            throw Errores.de(Status.CONFLICT, "Ya hay un negocio en /" + s + ".");
        }
        return s;
    }

    /** La dirección sugerida, o con -2, -3… si ya está ocupada. */
    static String slugLibre(String base) {
        String s = base;
        for (int i = 2; RESERVADOS.contains(s) || Negocio.porSlug(s).isPresent(); i++) {
            String sufijo = "-" + i;
            s = (base.length() + sufijo.length() > 60 ? base.substring(0, 60 - sufijo.length()) : base) + sufijo;
        }
        return s;
    }

    /** Los módulos pedidos, sin repetir. */
    static Set<String> modulos(List<String> pedidos) {
        Set<String> m = new LinkedHashSet<>();
        if (pedidos != null) {
            for (String p : pedidos) {
                String x = p == null ? "" : p.trim().toLowerCase(Locale.ROOT);
                if (!Modulo.TODOS.contains(x)) {
                    throw Errores.de(Status.BAD_REQUEST, "No existe el módulo «" + p + "».");
                }
                m.add(x);
            }
        }
        return m;
    }

    static TipoNegocio tipo(String tipo) {
        if (tipo == null || tipo.isBlank()) {
            return TipoNegocio.VENTA;
        }
        try {
            return TipoNegocio.valueOf(tipo.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw Errores.de(Status.BAD_REQUEST, "El tipo debe ser VENTA, RENTA o SERVICIO.");
        }
    }

    static String color(String color) {
        if (color == null || color.isBlank()) {
            return COLOR;
        }
        if (!color.matches("#[0-9a-fA-F]{6}")) {
            throw Errores.de(Status.BAD_REQUEST, "El color va en formato #rrggbb.");
        }
        return color.toLowerCase(Locale.ROOT);
    }
}
