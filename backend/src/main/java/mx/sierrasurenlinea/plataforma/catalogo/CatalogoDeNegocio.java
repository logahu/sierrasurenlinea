package mx.sierrasurenlinea.plataforma.catalogo;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.plataforma.catalogo.dto.CatalogoAdminDtos.CategoriaAdminDto;
import mx.sierrasurenlinea.plataforma.catalogo.dto.CatalogoAdminDtos.CategoriaEdicion;
import mx.sierrasurenlinea.plataforma.catalogo.dto.CatalogoAdminDtos.ProductoAdminDto;
import mx.sierrasurenlinea.plataforma.catalogo.dto.CatalogoAdminDtos.ProductoEdicion;
import mx.sierrasurenlinea.plataforma.catalogo.model.Categoria;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.catalogo.model.Producto;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.fotos.ImagenesPermitidas;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.historial.Cambios;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Catálogo de un negocio desde el panel: categorías y productos (en Encarguitos, sus tarifas por
 * zona). Un producto se oculta con {@code disponible = false}; solo se borra si nunca se pidió. Una
 * categoría solo se borra si ya no tiene productos. Todo cambio queda en la bitácora con el antes y el después. Corre
 * dentro de la transacción de quien llama.
 */
@ApplicationScoped
public class CatalogoDeNegocio {

    /** Límite de la columna caracteristicas (se guardan unidas con "|"). */
    static final int MAX_CARACTERISTICAS = 500;

    @Inject
    ImagenesPermitidas imagenes;

    // ---------------------------------------------------------------- Categorías

    public List<CategoriaAdminDto> categorias(Negocio n) {
        return Categoria.delNegocio(n).stream().map(CategoriaAdminDto::de).toList();
    }

    public CategoriaAdminDto crearCategoria(Negocio n, CategoriaEdicion e, Usuario quien) {
        Categoria c = new Categoria();
        c.negocio = n;
        c.nombre = e.nombre().trim();
        c.descripcion = limpio(e.descripcion());
        c.slug = slugLibre(n, e.nombre());
        c.orden = e.orden() != null ? e.orden()
                : Categoria.<Categoria>list("negocio", n).stream().mapToInt(x -> x.orden).max().orElse(0) + 1;
        c.persist();
        Bitacora.anotar(quien, n, Bitacora.CATEGORIA, c.id, "Creó la categoría " + c.nombre, null);
        return CategoriaAdminDto.de(c);
    }

    /** El slug no cambia al renombrar, para no romper enlaces que ya se compartieron. */
    public CategoriaAdminDto editarCategoria(Negocio n, Long id, CategoriaEdicion e, Usuario quien) {
        Categoria c = categoriaDe(n, id);
        Cambios cambios = new Cambios().campo("Nombre", c.nombre, e.nombre().trim())
                .largo("Descripción", c.descripcion, e.descripcion())
                .campo("Orden", c.orden, e.orden() != null ? e.orden() : c.orden);
        c.nombre = e.nombre().trim();
        c.descripcion = limpio(e.descripcion());
        if (e.orden() != null) {
            c.orden = e.orden();
        }
        if (cambios.hay()) {
            Bitacora.anotar(quien, n, Bitacora.CATEGORIA, c.id, "Editó la categoría " + c.nombre, cambios.toString());
        }
        return CategoriaAdminDto.de(c);
    }

    /**
     * Borra una categoría vacía. Si todavía tiene productos (aunque estén ocultos) se rechaza: hay
     * que moverlos antes a otra categoría, porque los productos no se borran.
     */
    public void eliminarCategoria(Negocio n, Long id, Usuario quien) {
        Categoria c = categoriaDe(n, id);
        long productos = Producto.count("categoria", c);
        if (productos > 0) {
            throw Errores.de(Status.CONFLICT, "«" + c.nombre + "» tiene " + productos
                    + (productos == 1 ? " producto" : " productos")
                    + ". Cámbialos a otra categoría antes de eliminarla.");
        }
        Bitacora.anotar(quien, n, Bitacora.CATEGORIA, c.id, "Eliminó la categoría " + c.nombre,
                "Orden: " + c.orden + "; Slug: " + c.slug);
        c.delete();
    }

    // ---------------------------------------------------------------- Productos

    /** Todos, también los ocultos, ordenados por categoría y nombre. */
    public List<ProductoAdminDto> productos(Negocio n) {
        return Producto.<Producto>list(
                        "select p from Producto p join fetch p.categoria c where c.negocio = ?1 order by c.orden, p.nombre", n)
                .stream().map(ProductoAdminDto::de).toList();
    }

    public ProductoAdminDto producto(Negocio n, Long id) {
        return ProductoAdminDto.de(productoDe(n, id));
    }

    public ProductoAdminDto crearProducto(Negocio n, ProductoEdicion e, Usuario quien) {
        Producto p = new Producto();
        // Mientras no haya fotos propias, un producto nuevo usa la imagen del negocio.
        p.imagenUrl = n.portadaUrl;
        p.disponible = true;
        aplicar(n, p, e);
        p.persist();
        Bitacora.anotar(quien, n, Bitacora.PRODUCTO, p.id, "Creó el producto " + p.nombre,
                "Precio: " + Cambios.texto(p.precio) + "; Categoría: " + p.categoria.nombre);
        return ProductoAdminDto.de(p);
    }

    public ProductoAdminDto editarProducto(Negocio n, Long id, ProductoEdicion e, Usuario quien) {
        Producto p = productoDe(n, id);
        String nombre = p.nombre;
        BigDecimal precio = p.precio;
        String unidad = p.unidadPrecio;
        String categoria = p.categoria.nombre;
        boolean destacado = p.destacado;
        boolean disponible = p.disponible;
        int bloques = p.bloquesCita;
        String descripcion = p.descripcion;
        String caracteristicas = p.caracteristicas;
        String imagen = p.imagenUrl;
        String galeria = p.galeria;
        aplicar(n, p, e);
        Cambios cambios = new Cambios().campo("Nombre", nombre, p.nombre).campo("Precio", precio, p.precio)
                .campo("Unidad", unidad, p.unidadPrecio)
                .campo("Categoría", categoria, p.categoria.nombre).campo("Destacado", destacado, p.destacado)
                .campo("Disponible", disponible, p.disponible).campo("Bloques de agenda", bloques, p.bloquesCita)
                .largo("Descripción", descripcion, p.descripcion)
                .largo("Características", caracteristicas, p.caracteristicas).largo("Foto principal", imagen, p.imagenUrl)
                .largo("Galería", galeria, p.galeria);
        if (cambios.hay()) {
            Bitacora.anotar(quien, n, Bitacora.PRODUCTO, p.id, "Editó el producto " + p.nombre, cambios.toString());
        }
        return ProductoAdminDto.de(p);
    }

    /** Mostrar u ocultar con un toque desde la lista. */
    public ProductoAdminDto cambiarDisponible(Negocio n, Long id, boolean disponible, Usuario quien) {
        Producto p = productoDe(n, id);
        if (p.disponible != disponible) {
            Bitacora.anotar(quien, n, Bitacora.PRODUCTO, p.id,
                    (disponible ? "Mostró el producto " : "Ocultó el producto ") + p.nombre, null);
        }
        p.disponible = disponible;
        return ProductoAdminDto.de(p);
    }

    /**
     * Borra un producto que nunca se pidió (sus avisos de retoque se van con él, por la base). Si ya
     * está en algún pedido o cita se rechaza: el historial apunta a él, y para quitarlo del sitio
     * basta con ocultarlo.
     */
    public void eliminarProducto(Negocio n, Long id, Usuario quien) {
        Producto p = productoDe(n, id);
        long pedidos = vecesPedido(p);
        if (pedidos > 0) {
            throw Errores.de(Status.CONFLICT, "«" + p.nombre + "» ya aparece en " + pedidos
                    + (pedidos == 1 ? " pedido o cita" : " pedidos o citas")
                    + ". Para quitarlo del sitio, ocúltalo.");
        }
        Bitacora.anotar(quien, n, Bitacora.PRODUCTO, p.id, "Eliminó el producto " + p.nombre,
                "Precio: " + Cambios.texto(p.precio) + "; Categoría: " + p.categoria.nombre);
        p.delete();
    }

    /**
     * Renglones de pedido (y citas) que apuntan al producto. En SQL directo porque las órdenes ya
     * dependen del catálogo y al revés sería un ciclo entre paquetes.
     */
    private static long vecesPedido(Producto p) {
        Number n = (Number) Producto.getEntityManager()
                .createNativeQuery("select count(*) from pedido_linea where producto_id = ?1")
                .setParameter(1, p.id)
                .getSingleResult();
        return n.longValue();
    }

    private void aplicar(Negocio n, Producto p, ProductoEdicion e) {
        p.nombre = e.nombre().trim();
        p.descripcion = limpio(e.descripcion());
        p.precio = e.precio();
        p.unidadPrecio = limpio(e.unidadPrecio());
        p.caracteristicas = unir(e.caracteristicas());
        p.categoria = categoriaDe(n, e.categoriaId());
        p.destacado = e.destacado();
        if (e.disponible() != null) {
            p.disponible = e.disponible();
        }
        if (e.bloquesCita() != null) {
            p.bloquesCita = e.bloquesCita();
        }
        String imagen = imagenes.validar(n, e.imagenUrl());
        if (imagen != null) {
            p.imagenUrl = imagen;
        }
        if (e.galeria() != null) {
            List<String> fotos = e.galeria().stream()
                    .map(u -> imagenes.validar(n, u))
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            p.galeria = fotos.isEmpty() ? null : String.join("|", fotos);
        }
    }

    private static Categoria categoriaDe(Negocio n, Long id) {
        Categoria c = id == null ? null : Categoria.findById(id);
        if (c == null || !c.negocio.id.equals(n.id)) {
            throw Errores.de(Status.BAD_REQUEST, "Esa categoría no es de " + n.nombre + ".");
        }
        return c;
    }

    private static Producto productoDe(Negocio n, Long id) {
        Producto p = Producto.buscarCompleto(id);
        if (p == null || !p.categoria.negocio.id.equals(n.id)) {
            throw Errores.de(Status.NOT_FOUND, "No existe ese producto en " + n.nombre + ".");
        }
        return p;
    }

    /** "Arreglos de Temporada" → "arreglos-de-temporada"; si ya existe en el negocio, "-2", "-3"... */
    static String slugLibre(Negocio n, String nombre) {
        String base = slug(nombre);
        String candidato = base;
        for (int i = 2; Categoria.count("negocio = ?1 and slug = ?2", n, candidato) > 0; i++) {
            candidato = base + "-" + i;
        }
        return candidato;
    }

    // ---------------------------------------------------------------- Reglas (sin base de datos)

    /** Une la lista con "|" (el separador que usa la columna), sin vacíos ni "|" sueltos. */
    static String unir(List<String> lista) {
        if (lista == null) {
            return null;
        }
        String unido = String.join("|", lista.stream()
                .filter(Objects::nonNull)
                .map(s -> s.replace('|', '/').trim())
                .filter(s -> !s.isEmpty())
                .toList());
        if (unido.length() > MAX_CARACTERISTICAS) {
            throw Errores.de(Status.BAD_REQUEST,
                    "Las características juntas pueden tener hasta " + MAX_CARACTERISTICAS + " caracteres.");
        }
        return unido.isEmpty() ? null : unido;
    }

    /** Sin acentos, en minúsculas y con guiones; máximo 50 letras. */
    public static String slug(String texto) {
        String s = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
        if (s.length() > 50) {
            s = s.substring(0, 50).replaceAll("-+$", "");
        }
        return s.isEmpty() ? "categoria" : s;
    }

    static String limpio(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
