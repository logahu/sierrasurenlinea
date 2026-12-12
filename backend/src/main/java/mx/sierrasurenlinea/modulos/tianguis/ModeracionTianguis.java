package mx.sierrasurenlinea.modulos.tianguis;

import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.tianguis.AnuncioTianguis.Estado;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.AnuncioAdmin;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.AnuncioEdicion;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.Pagina;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.ReporteAdmin;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.Resumen;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.historial.Bitacora;
import mx.sierrasurenlinea.plataforma.seguridad.Usuario;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Moderación del tianguis desde el panel: anuncios (alta, edición, estados, borrado), reportes y
 * vencimientos. Todo cambio queda en la bitácora. Corre dentro de la transacción de quien llama.
 */
@ApplicationScoped
public class ModeracionTianguis {

    static final String BITACORA = "TIANGUIS";
    static final int MAX_TAMANO = 100;

    @Inject
    TianguisServicio servicio;

    /** Filtros de la lista del panel (todos opcionales). */
    public record Filtros(String estado, String categoria, String q, Long vendedor, int pagina, int tamano) {
    }

    public Resumen resumen() {
        return new Resumen(AnuncioTianguis.count("estado", Estado.PENDIENTE), ReporteTianguis.count("atendido", false));
    }

    // ---------------------------------------------------------------- Anuncios

    public Pagina<AnuncioAdmin> anuncios(Filtros f) {
        StringBuilder w = new StringBuilder("from AnuncioTianguis a where 1 = 1");
        Map<String, Object> p = new HashMap<>();
        if (f.estado() != null && !f.estado().isBlank()) {
            w.append(" and a.estado = :estado");
            p.put("estado", estado(f.estado()));
        }
        if (f.categoria() != null && !f.categoria().isBlank()) {
            w.append(" and a.categoria.slug = :categoria");
            p.put("categoria", f.categoria());
        }
        if (f.vendedor() != null) {
            w.append(" and a.vendedor.id = :vendedor");
            p.put("vendedor", f.vendedor());
        }
        String[] palabras = Tianguis.normalizar(f.q()).split(" ");
        for (int i = 0; i < palabras.length && i < 8; i++) {
            if (!palabras[i].isBlank()) {
                w.append(" and (a.busqueda like :q").append(i).append(" or a.vendedor.whatsapp like :q").append(i)
                        .append(" or lower(a.vendedor.nombre) like :q").append(i).append(")");
                p.put("q" + i, "%" + palabras[i] + "%");
            }
        }
        int t = Math.max(1, Math.min(f.tamano(), MAX_TAMANO));
        int pag = Math.max(0, f.pagina());
        var consulta = AnuncioTianguis.<AnuncioTianguis>find(w + " order by " + orden(f.estado()) + ", a.id desc", p);
        long total = consulta.count();
        List<AnuncioAdmin> lista = consulta.page(Page.of(pag, t)).list().stream().map(AnuncioAdmin::de).toList();
        return new Pagina<>(lista, total, pag, t, (int) Math.ceil(total / (double) t));
    }

    public AnuncioAdmin anuncio(Long id) {
        return AnuncioAdmin.de(buscar(id));
    }

    /** Alta desde el panel; con {@code publicar} queda publicado por 30 días de una vez. */
    public AnuncioAdmin crear(Negocio t, AnuncioEdicion e, Usuario quien) {
        AnuncioTianguis a = new AnuncioTianguis();
        llenar(a, e);
        a.estado = Estado.PENDIENTE;
        if (e.publicar()) {
            a.cambiarEstado(Estado.PUBLICADO, null, Tianguis.ahora());
        }
        a.persist();
        Bitacora.anotar(quien, t, BITACORA, a.id, "Creó el anuncio «" + a.titulo + "»", a.estado.name());
        return AnuncioAdmin.de(a);
    }

    /** Edición desde el panel: no cambia el estado (para eso está {@link #cambiarEstado}). */
    public AnuncioAdmin editar(Negocio t, Long id, AnuncioEdicion e, Usuario quien) {
        AnuncioTianguis a = buscar(id);
        llenar(a, e);
        Bitacora.anotar(quien, t, BITACORA, a.id, "Editó el anuncio «" + a.titulo + "»", null);
        return AnuncioAdmin.de(a);
    }

    private void llenar(AnuncioTianguis a, AnuncioEdicion e) {
        servicio.llenar(a, new TianguisServicio.Datos(e.categoria(), e.titulo(), e.descripcion(), e.precio(),
                e.tipoPrecio(), e.negociable(), e.condicion(), e.atributos(), e.ubicacion(), e.fotos()));
        a.modalidad = modalidad(e.modalidad());
        a.destacado = e.destacado();
        if (e.vendedorId() != null) {
            a.vendedor = VendedorTianguis.<VendedorTianguis>findByIdOptional(e.vendedorId())
                    .orElseThrow(() -> Errores.de(Status.BAD_REQUEST, "No existe ese vendedor."));
        } else if (e.vendedorWhatsapp() != null && !e.vendedorWhatsapp().isBlank()) {
            String w = Tianguis.whatsapp(e.vendedorWhatsapp());
            if (VendedorTianguis.porWhatsapp(w).isEmpty() && (e.vendedorNombre() == null || e.vendedorNombre().isBlank())) {
                throw Errores.de(Status.BAD_REQUEST, "Escribe el nombre del vendedor nuevo.");
            }
            a.vendedor = VendedorTianguis.obtener(e.vendedorNombre(), w);
        } else if (a.vendedor == null) {
            throw Errores.de(Status.BAD_REQUEST, "Elige el vendedor o da de alta uno nuevo.");
        }
    }

    /** Publicar, pausar, marcar vendido, rechazar (con motivo)… con las transiciones válidas. */
    public AnuncioAdmin cambiarEstado(Negocio t, Long id, String estado, String motivo, Usuario quien) {
        AnuncioTianguis a = buscar(id);
        Estado antes = a.estado;
        Estado nuevo = estado(estado);
        a.cambiarEstado(nuevo, motivo, Tianguis.ahora());
        a.actualizado = Tianguis.ahora();
        if (antes != nuevo && (nuevo == Estado.PUBLICADO || nuevo == Estado.RECHAZADO)) {
            // Al resolver la moderación, los reportes pendientes quedan atendidos.
            ReporteTianguis.update("atendido = true where anuncio = ?1 and atendido = false", a);
        }
        Bitacora.anotar(quien, t, BITACORA, a.id, "Anuncio «" + a.titulo + "»: " + antes + " → " + nuevo,
                nuevo == Estado.RECHAZADO ? a.motivoRechazo : null);
        return AnuncioAdmin.de(a);
    }

    public void borrar(Negocio t, Long id, Usuario quien) {
        AnuncioTianguis a = buscar(id);
        ReporteTianguis.delete("anuncio", a);
        Bitacora.anotar(quien, t, BITACORA, a.id, "Borró el anuncio «" + a.titulo + "»", a.estado.name());
        a.delete();
    }

    private static AnuncioTianguis buscar(Long id) {
        return AnuncioTianguis.<AnuncioTianguis>findByIdOptional(id)
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "No existe ese anuncio."));
    }

    // ---------------------------------------------------------------- Reportes y vencimientos

    public List<ReporteAdmin> reportes(boolean atendidos) {
        return ReporteTianguis.<ReporteTianguis>list("atendido = ?1 order by fecha desc", atendidos).stream()
                .limit(300).map(ReporteAdmin::de).toList();
    }

    /** Marca atendidos los reportes de un anuncio (p. ej. tras revisarlo y dejarlo como estaba). */
    public AnuncioAdmin atenderReportes(Negocio t, Long id, Usuario quien) {
        AnuncioTianguis a = buscar(id);
        long n = ReporteTianguis.update("atendido = true where anuncio = ?1 and atendido = false", a);
        Bitacora.anotar(quien, t, BITACORA, a.id, "Atendió " + n + " reporte(s) de «" + a.titulo + "»", null);
        return AnuncioAdmin.de(a);
    }

    /** Corre ya la revisión de vencimientos (la tarea diaria la hace sola). */
    public Resumen vencerAhora() {
        servicio.vencer();
        return resumen();
    }

    // ---------------------------------------------------------------- Reglas (sin base de datos)

    static Estado estado(String e) {
        try {
            return Estado.valueOf(e.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw Errores.de(Status.BAD_REQUEST, "Estado no válido.");
        }
    }

    /** Pendientes: los más viejos primero (para atenderlos en orden). Lo demás: lo más reciente. */
    static String orden(String estado) {
        return estado != null && estado.equalsIgnoreCase("PENDIENTE") ? "a.actualizado asc" : "a.actualizado desc";
    }

    /** Vacío = clasificado. */
    static AnuncioTianguis.Modalidad modalidad(String m) {
        try {
            return m == null || m.isBlank() ? AnuncioTianguis.Modalidad.CLASIFICADO
                    : AnuncioTianguis.Modalidad.valueOf(m.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw Errores.de(Status.BAD_REQUEST, "Modalidad no válida.");
        }
    }
}
