package mx.sierrasurenlinea.modulos.tianguis;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.Response.Status;
import mx.sierrasurenlinea.modulos.tianguis.AnuncioTianguis.Estado;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.CategoriaCorta;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.Gestion;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.PermisoFoto;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.Publicacion;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.Publicado;
import mx.sierrasurenlinea.modulos.tianguis.TianguisDtos.Reporte;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.comun.Errores;
import mx.sierrasurenlinea.plataforma.fotos.AlmacenFotos;
import mx.sierrasurenlinea.plataforma.fotos.Foto;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Publicar en el tianguis sin cuenta (fase 2): fotos, alta (queda en revisión), gestión con el
 * enlace privado del vendedor y reportes del público, con sus límites anti-abuso. Corre dentro de
 * la transacción de quien llama.
 */
@ApplicationScoped
public class PublicacionesTianguis {

    private static final List<Estado> ACTIVOS = List.of(Estado.PENDIENTE, Estado.PUBLICADO, Estado.PAUSADO);
    private static final Map<String, String> EXTENSIONES = Map.of("image/webp", "webp", "image/jpeg", "jpg");
    static final long MAX_BYTES_FOTO = 1_500_000;

    @Inject
    TianguisServicio servicio;

    @Inject
    LimitesTianguis limites;

    @Inject
    AlmacenFotos almacen;

    @Inject
    CatalogoTianguis catalogo;

    /** Permiso para subir una foto del anuncio directo a R2 (sin cuenta; limitado por IP). */
    public PermisoFoto permisoFoto(Negocio tianguis, String tipo, Long bytes, String ip) {
        if (!almacen.configurado()) {
            throw Errores.de(Status.SERVICE_UNAVAILABLE, "Por ahora no se pueden subir fotos. Intenta más tarde.");
        }
        String extension = EXTENSIONES.get(tipo);
        if (extension == null) {
            throw Errores.de(Status.BAD_REQUEST, "Solo se aceptan fotos WebP o JPEG.");
        }
        if (bytes < 1 || bytes > MAX_BYTES_FOTO) {
            throw Errores.de(Status.BAD_REQUEST, "La foto pesa demasiado (máximo 1.5 MB).");
        }
        if (!limites.fotosPorIp.permitir(ip)) {
            throw Errores.de(Status.TOO_MANY_REQUESTS, "Subiste muchas fotos seguidas. Espera un rato.");
        }
        String clave = "negocios/" + tianguis.slug + "/" + UUID.randomUUID() + "." + extension;
        Foto f = new Foto();
        f.negocio = tianguis;
        f.clave = clave;
        f.url = almacen.urlDe(clave);
        f.tipo = tipo;
        f.bytes = bytes;
        f.subida = Instant.now();
        f.persist();
        // La URL firmada exige ese tipo y ese tamaño exactos: R2 rechaza cualquier otro archivo.
        return new PermisoFoto(almacen.urlParaSubir(clave, tipo, bytes, 600), f.url, tipo, bytes);
    }

    /**
     * Publica sin cuenta: queda PENDIENTE hasta que lo apruebe el moderador. Devuelve el token del
     * enlace privado de gestión (solo esta vez; se guarda su hash).
     */
    public Publicado publicar(Publicacion p, String ip) {
        if (p.sitioWeb() != null && !p.sitioWeb().isBlank()) {
            throw Errores.de(Status.BAD_REQUEST, "No se pudo enviar tu anuncio."); // honeypot
        }
        if (!p.aceptaReglas()) {
            throw Errores.de(Status.BAD_REQUEST, "Acepta las reglas de publicación para continuar.");
        }
        String whatsapp = Tianguis.whatsapp(p.vendedorWhatsapp());
        VendedorTianguis v = VendedorTianguis.porWhatsapp(whatsapp).orElse(null);
        if (v != null && v.bloqueado) {
            throw Errores.de(Status.FORBIDDEN, "Este WhatsApp no puede publicar en el tianguis.");
        }
        LocalDateTime ahora = Tianguis.ahora();
        if (v != null && AnuncioTianguis.count("vendedor = ?1 and fechaCreacion > ?2", v, ahora.minusDays(1))
                >= limites.porWhatsappAlDia) {
            throw Errores.de(Status.TOO_MANY_REQUESTS,
                    "Ya enviaste " + limites.porWhatsappAlDia + " anuncios hoy. Vuelve a intentar mañana.");
        }
        if (v != null && AnuncioTianguis.count("vendedor = ?1 and estado in ?2", v, ACTIVOS) >= limites.activosPorVendedor) {
            throw Errores.de(Status.TOO_MANY_REQUESTS, "Tienes " + limites.activosPorVendedor
                    + " anuncios activos. Marca alguno como vendido o páusalo para publicar otro.");
        }
        if (!limites.publicarPorIp.permitir(ip)) {
            throw Errores.de(Status.TOO_MANY_REQUESTS, "Se enviaron muchos anuncios desde esta conexión. Intenta mañana.");
        }
        AnuncioTianguis a = new AnuncioTianguis();
        a.vendedor = VendedorTianguis.obtener(p.vendedorNombre(), whatsapp);
        servicio.llenar(a, datos(p));
        a.estado = Estado.PENDIENTE;
        a.ipOrigen = ip;
        String token = Tianguis.nuevoToken();
        a.tokenHash = Tianguis.hash(token);
        a.persist();
        return new Publicado(a.id, token, a.estado.name());
    }

    /** Lo que ve el vendedor en su enlace privado: estado, motivo de rechazo y qué puede hacer. */
    public Gestion gestion(String token) {
        return gestionDe(porToken(token));
    }

    /** El vendedor corrige su anuncio: vuelve a revisión (PENDIENTE). */
    public Gestion editar(String token, Publicacion p) {
        AnuncioTianguis a = porToken(token);
        if (a.vendedor.bloqueado) {
            throw Errores.de(Status.FORBIDDEN, "Este WhatsApp no puede publicar en el tianguis.");
        }
        if (a.estado == Estado.VENDIDO) {
            throw Errores.de(Status.CONFLICT, "Este anuncio ya está vendido; publica uno nuevo.");
        }
        servicio.llenar(a, datos(p));
        if (p.vendedorNombre() != null && !p.vendedorNombre().isBlank()) {
            a.vendedor.nombre = p.vendedorNombre().trim();
        }
        a.estado = Estado.PENDIENTE;
        a.pausadoPor = null;
        a.motivoRechazo = null;
        return gestionDe(a);
    }

    /** vendido, pausar, reanudar o renovar (30 días más, máximo 3 veces). */
    public Gestion accion(String token, String accion) {
        AnuncioTianguis a = porToken(token);
        Gestion g = gestionDe(a);
        LocalDateTime ahora = Tianguis.ahora();
        switch (accion) {
            case "vendido" -> {
                exigir(g.puedeMarcarVendido(), "Este anuncio no se puede marcar como vendido.");
                a.marcarVendido(ahora);
            }
            case "pausar" -> {
                exigir(g.puedePausar(), "Solo se puede pausar un anuncio publicado.");
                a.pausar(AnuncioTianguis.POR_VENDEDOR);
            }
            case "reanudar" -> {
                exigir(g.puedeReanudar(), "Este anuncio no se puede reanudar.");
                if (a.fechaVencimiento != null && a.fechaVencimiento.isAfter(ahora)) {
                    a.estado = Estado.PUBLICADO;
                } else {
                    a.estado = Estado.VENCIDO;
                }
                a.pausadoPor = null;
            }
            case "renovar" -> {
                exigir(g.puedeRenovar(), a.renovaciones >= Tianguis.MAX_RENOVACIONES
                        ? "Ya lo renovaste " + Tianguis.MAX_RENOVACIONES + " veces; publícalo de nuevo."
                        : "Este anuncio no se puede renovar.");
                a.estado = Estado.PUBLICADO;
                a.fechaVencimiento = ahora.plusDays(Tianguis.DIAS_PUBLICADO);
                a.renovaciones++;
            }
            default -> throw Errores.de(Status.NOT_FOUND, "Acción no válida.");
        }
        a.actualizado = ahora;
        return gestionDe(a);
    }

    /** Reportar un anuncio visible. Con 3 reportes sin atender, se pausa hasta que lo revisen. */
    public void reportar(Long id, Reporte r, String ip) {
        AnuncioTianguis a = catalogo.visible(id);
        String motivo = r.motivo().trim().toUpperCase(Locale.ROOT);
        if (!ReporteTianguis.MOTIVOS.containsKey(motivo)) {
            throw Errores.de(Status.BAD_REQUEST, "Motivo no válido.");
        }
        if (!limites.reportePorAnuncio.permitir(ip + "#" + a.id)) {
            throw Errores.de(Status.TOO_MANY_REQUESTS, "Ya reportaste este anuncio. Gracias, lo revisaremos.");
        }
        if (!limites.reportesPorIp.permitir(ip)) {
            throw Errores.de(Status.TOO_MANY_REQUESTS, "Enviaste muchos reportes. Intenta más tarde.");
        }
        ReporteTianguis rep = new ReporteTianguis();
        rep.anuncio = a;
        rep.motivo = motivo;
        rep.comentario = Tianguis.limpio(r.comentario());
        rep.ip = ip;
        rep.persist();
        if (a.estado == Estado.PUBLICADO && ReporteTianguis.sinAtender(a) >= ReporteTianguis.PARA_PAUSAR) {
            a.pausar(AnuncioTianguis.POR_REPORTES);
        }
    }

    private static AnuncioTianguis porToken(String token) {
        if (token == null || token.length() < 20 || token.length() > 100) {
            throw Errores.de(Status.NOT_FOUND, "Este enlace no es válido.");
        }
        return AnuncioTianguis.<AnuncioTianguis>find("tokenHash", Tianguis.hash(token)).firstResultOptional()
                .orElseThrow(() -> Errores.de(Status.NOT_FOUND, "Este enlace no es válido."));
    }

    static TianguisServicio.Datos datos(Publicacion p) {
        return new TianguisServicio.Datos(p.categoria(), p.titulo(), p.descripcion(), p.precio(), p.tipoPrecio(),
                p.negociable(), p.condicion(), p.atributos(), p.ubicacion(), p.fotos());
    }

    // ------------------------------------------------------------------ Reglas (sin base de datos)

    /** La vista del vendedor y qué acciones le tocan según el estado del anuncio (vencido cuenta aunque no se haya marcado). */
    static Gestion gestionDe(AnuncioTianguis a) {
        LocalDateTime ahora = Tianguis.ahora();
        boolean bloqueado = a.vendedor.bloqueado;
        boolean vencido = a.estado == Estado.VENCIDO
                || (a.estado == Estado.PUBLICADO && a.fechaVencimiento != null && !a.fechaVencimiento.isAfter(ahora));
        String estado = vencido ? Estado.VENCIDO.name() : a.estado.name();
        return new Gestion(a.id, a.idSlug(), a.titulo, a.descripcion, a.precio, a.tipoPrecio.name(), a.negociable,
                a.condicionTexto(),
                estado, a.listaFotos(), CategoriaCorta.de(a.categoria), a.mapaAtributos(), a.ubicacion,
                a.vendedor.nombre, a.vendedor.whatsapp, a.motivoRechazo, a.pausadoPor, a.fechaCreacion,
                a.fechaPublicacion, a.fechaVencimiento, a.fechaVendido, a.renovaciones,
                Math.max(0, Tianguis.MAX_RENOVACIONES - a.renovaciones), a.vistas,
                !bloqueado && a.estado != Estado.VENDIDO,
                !bloqueado && a.estado == Estado.PUBLICADO && !vencido,
                !bloqueado && a.estado == Estado.PAUSADO && AnuncioTianguis.POR_VENDEDOR.equals(a.pausadoPor),
                !bloqueado && (vencido || a.estado == Estado.PUBLICADO) && a.renovaciones < Tianguis.MAX_RENOVACIONES,
                !bloqueado && !a.esServicio() && (a.estado == Estado.PUBLICADO || a.estado == Estado.PAUSADO || vencido),
                bloqueado);
    }

    private static void exigir(boolean condicion, String mensaje) {
        if (!condicion) {
            throw Errores.de(Status.CONFLICT, mensaje);
        }
    }
}
