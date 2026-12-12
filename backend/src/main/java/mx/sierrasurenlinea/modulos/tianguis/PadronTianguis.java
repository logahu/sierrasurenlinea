package mx.sierrasurenlinea.modulos.tianguis;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.tianguis.AnuncioTianguis.Estado;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.CategoriaDto;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.CategoriaEdicion;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.VendedorAdmin;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.VendedorEdicion;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.util.List;
import java.util.Locale;

/**
 * Padrón del tianguis desde el panel: categorías (con sus campos) y vendedores (alta, verificación,
 * bloqueo). Todo cambio queda en la bitácora. Corre dentro de la transacción de quien llama.
 */
@ApplicationScoped
public class PadronTianguis {

    private static final String BITACORA = ModeracionTianguis.BITACORA;

    // ---------------------------------------------------------------- Categorías

    public List<CategoriaDto> categorias() {
        return CategoriaTianguis.<CategoriaTianguis>list("order by orden, nombre").stream()
                .map(c -> CategoriaDto.de(c, AnuncioTianguis.count("categoria", c))).toList();
    }

    public CategoriaDto crearCategoria(Negocio t, CategoriaEdicion e, Usuario quien) {
        CategoriaTianguis c = new CategoriaTianguis();
        llenar(c, e);
        c.persist();
        Bitacora.anotar(quien, t, BITACORA, c.id, "Creó la categoría «" + c.nombre + "»", null);
        return CategoriaDto.de(c, 0);
    }

    public CategoriaDto editarCategoria(Negocio t, Long id, CategoriaEdicion e, Usuario quien) {
        CategoriaTianguis c = categoria(id);
        llenar(c, e);
        Bitacora.anotar(quien, t, BITACORA, c.id, "Editó la categoría «" + c.nombre + "»", null);
        return CategoriaDto.de(c, AnuncioTianguis.count("categoria", c));
    }

    /** Solo si no tiene anuncios; si los tiene, se desactiva. */
    public void borrarCategoria(Negocio t, Long id, Usuario quien) {
        CategoriaTianguis c = categoria(id);
        if (AnuncioTianguis.count("categoria", c) > 0) {
            throw Errores.de(Status.CONFLICT, "Tiene anuncios: mejor desactívala.");
        }
        Bitacora.anotar(quien, t, BITACORA, c.id, "Borró la categoría «" + c.nombre + "»", null);
        c.delete();
    }

    private static CategoriaTianguis categoria(Long id) {
        return CategoriaTianguis.<CategoriaTianguis>findByIdOptional(id)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe esa categoría."));
    }

    private static void llenar(CategoriaTianguis c, CategoriaEdicion e) {
        String slug = Tianguis.slug(e.slug());
        if (slug.isEmpty()) {
            throw Errores.de(Status.BAD_REQUEST, "El slug solo lleva letras, números y guiones.");
        }
        if (CategoriaTianguis.count("slug = ?1 and id <> ?2", slug, c.id == null ? -1L : c.id) > 0) {
            throw Errores.de(Status.CONFLICT, "Ya hay una categoría con ese slug.");
        }
        c.nombre = e.nombre().trim();
        c.slug = slug;
        c.icono = Tianguis.limpio(e.icono());
        c.orden = e.orden();
        c.activa = e.activa();
        CategoriaTianguis.Tipo tipo = tipo(e.tipo());
        if (c.id != null && tipo != c.tipo && AnuncioTianguis.count("categoria", c) > 0) {
            throw Errores.de(Status.CONFLICT, "La categoría ya tiene anuncios; no se puede cambiar entre artículo y servicio.");
        }
        c.tipo = tipo;
        c.camposAtributos = CampoAtributo.escribir(CampoAtributo.validarDefinicion(e.campos()));
    }

    /** Vacío = artículo. */
    static CategoriaTianguis.Tipo tipo(String t) {
        try {
            return t == null || t.isBlank() ? CategoriaTianguis.Tipo.ARTICULO
                    : CategoriaTianguis.Tipo.valueOf(t.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw Errores.de(Status.BAD_REQUEST, "Tipo de categoría no válido.");
        }
    }

    // ---------------------------------------------------------------- Vendedores

    public List<VendedorAdmin> vendedores(String q) {
        String b = Tianguis.normalizar(q);
        List<VendedorTianguis> l = b.isEmpty()
                ? VendedorTianguis.list("order by fechaRegistro desc")
                : VendedorTianguis.list("lower(nombre) like ?1 or whatsapp like ?1 order by nombre", "%" + b + "%");
        return l.stream().limit(200).map(VendedorAdmin::de).toList();
    }

    public VendedorAdmin crearVendedor(Negocio t, VendedorEdicion e, Usuario quien) {
        String w = Tianguis.whatsapp(e.whatsapp());
        if (VendedorTianguis.porWhatsapp(w).isPresent()) {
            throw Errores.de(Status.CONFLICT, "Ya hay un vendedor con ese WhatsApp.");
        }
        VendedorTianguis v = new VendedorTianguis();
        v.whatsapp = w;
        v.nombre = e.nombre().trim();
        v.notasInternas = Tianguis.limpio(e.notasInternas());
        v.persist();
        Bitacora.anotar(quien, t, BITACORA, v.id, "Dio de alta al vendedor " + v.nombre, null);
        return VendedorAdmin.de(v);
    }

    public VendedorAdmin editarVendedor(Negocio t, Long id, VendedorEdicion e, Usuario quien) {
        VendedorTianguis v = vendedor(id);
        String w = Tianguis.whatsapp(e.whatsapp());
        if (VendedorTianguis.count("whatsapp = ?1 and id <> ?2", w, v.id) > 0) {
            throw Errores.de(Status.CONFLICT, "Ya hay un vendedor con ese WhatsApp.");
        }
        v.whatsapp = w;
        v.nombre = e.nombre().trim();
        v.notasInternas = Tianguis.limpio(e.notasInternas());
        Bitacora.anotar(quien, t, BITACORA, v.id, "Editó al vendedor " + v.nombre, null);
        return VendedorAdmin.de(v);
    }

    /** Verificado: el administrador confirmó su WhatsApp a mano. */
    public VendedorAdmin verificar(Negocio t, Long id, boolean valor, Usuario quien) {
        VendedorTianguis x = vendedor(id);
        x.verificado = valor;
        Bitacora.anotar(quien, t, BITACORA, x.id, (valor ? "Verificó" : "Quitó la verificación de") + " al vendedor " + x.nombre, null);
        return VendedorAdmin.de(x);
    }

    /**
     * Bloquear: no puede publicar y sus anuncios publicados o pendientes se pausan. Al
     * desbloquear, esos vuelven a revisión (PENDIENTE).
     */
    public VendedorAdmin bloquear(Negocio t, Long id, boolean valor, Usuario quien) {
        VendedorTianguis x = vendedor(id);
        x.bloqueado = valor;
        if (valor) {
            AnuncioTianguis.update("estado = ?1, pausadoPor = ?2 where vendedor = ?3 and estado in ?4",
                    Estado.PAUSADO, AnuncioTianguis.POR_BLOQUEO, x, List.of(Estado.PUBLICADO, Estado.PENDIENTE));
        } else {
            AnuncioTianguis.update("estado = ?1, pausadoPor = null where vendedor = ?2 and estado = ?3 and pausadoPor = ?4",
                    Estado.PENDIENTE, x, Estado.PAUSADO, AnuncioTianguis.POR_BLOQUEO);
        }
        Bitacora.anotar(quien, t, BITACORA, x.id, (valor ? "Bloqueó" : "Desbloqueó") + " al vendedor " + x.nombre, null);
        return VendedorAdmin.de(x);
    }

    private static VendedorTianguis vendedor(Long id) {
        return VendedorTianguis.<VendedorTianguis>findByIdOptional(id)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese vendedor."));
    }
}
