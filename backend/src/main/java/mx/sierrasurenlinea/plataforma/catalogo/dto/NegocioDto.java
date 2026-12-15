package mx.sierrasurenlinea.plataforma.catalogo.dto;

import mx.sierrasurenlinea.plataforma.catalogo.model.Modulo;
import mx.sierrasurenlinea.plataforma.catalogo.model.Negocio;
import mx.sierrasurenlinea.plataforma.catalogo.model.TipoNegocio;

import java.util.List;

/**
 * Vista pública de un negocio con sus datos de contacto. En el listado
 * {@code categorias} va vacío; en el detalle trae las categorías del negocio.
 */
public record NegocioDto(
        Long id,
        String slug,
        String nombre,
        String eslogan,
        String descripcion,
        TipoNegocio tipo,
        String colorPrimario,
        String portadaUrl,
        String whatsapp,
        String telefono,
        String direccion,
        String horario,
        /** Ubicación: si tiene local, colonia, referencias y pin (cuando es solo en línea, van vacíos en lo público). */
        boolean atencionEnLocal,
        /** Citas con horarios libres (cuánto dura cada una lo da la disponibilidad de la agenda). */
        boolean agendaActiva,
        String colonia,
        String referencias,
        java.math.BigDecimal lat,
        java.math.BigDecimal lng,
        /** Perfil en Google Maps y enlace para dejar reseña (opcionales). */
        String googleMapsUrl,
        String googleResenasUrl,
        /** Videos de YouTube (ids): presentación con su fragmento (segundos) y los de «Así trabajamos». */
        String videoPresentacion,
        Integer videoInicio,
        Integer videoFin,
        List<String> videosProceso,
        /** Redes: usuario de Instagram, página de Facebook y códigos de videos de Instagram. */
        String instagram,
        String facebook,
        List<String> videosInstagram,
        /** Fotos del carrusel de su página. */
        List<String> galeria,
        boolean soloMayoresEdad,
        /** Si se muestra dentro de la app de Google Play. */
        boolean visibleApp,
        /** PUBLICO o PRUEBAS (los probadores ven también los negocios en pruebas). */
        String estado,
        Integer topeAdelanto,
        /** COMPRA, RENTA o CITA; null en servicios. */
        String modoPedido,
        /** Su giro en la portada: {slug, nombre, icono}. */
        GiroDto.Resumen giro,
        /** Fecha de alta (etiqueta «Nuevo» y orden «Nuevos»). */
        java.time.LocalDateTime creadoEn,
        /** Tiene un anuncio DIRECTORIO vigente: va primero con la etiqueta «Patrocinado». */
        boolean patrocinado,
        List<CategoriaDto> categorias,
        /** Solo servicios: tarjetas visibles de la lista del mandado. */
        List<TipoEncargoDto> tiposEncargo,
        /** Módulos prendidos (agenda, whatsapp, taxis): deciden qué pantallas muestra el sitio. */
        List<String> modulos) {

    public static NegocioDto resumen(Negocio n) {
        return de(n, List.of(), List.of());
    }

    public static NegocioDto resumen(Negocio n, boolean patrocinado) {
        return de(n, List.of(), List.of(), patrocinado);
    }

    public static NegocioDto de(Negocio n, List<CategoriaDto> categorias, List<TipoEncargoDto> tiposEncargo) {
        return de(n, categorias, tiposEncargo, false);
    }

    public static NegocioDto de(Negocio n, List<CategoriaDto> categorias, List<TipoEncargoDto> tiposEncargo,
                                boolean patrocinado) {
        return new NegocioDto(n.id, n.slug, n.nombre, n.eslogan, n.descripcion, n.tipo,
                n.colorPrimario, n.portadaUrl, n.whatsapp, n.telefono, n.atencionEnLocal ? n.direccion : null, n.horario,
                n.atencionEnLocal, n.tieneModulo(Modulo.AGENDA), n.atencionEnLocal ? n.colonia : null, n.atencionEnLocal ? n.referencias : null,
                n.atencionEnLocal ? n.lat : null, n.atencionEnLocal ? n.lng : null,
                n.googleMapsUrl, n.googleResenasUrl,
                n.videoPresentacion, n.videoInicio, n.videoFin,
                mx.sierrasurenlinea.plataforma.catalogo.model.VideosYoutube.separar(n.videosProceso),
                n.instagram, n.facebook, mx.sierrasurenlinea.plataforma.catalogo.model.RedesSociales.separar(n.videosInstagram),
                mx.sierrasurenlinea.plataforma.catalogo.model.RedesSociales.separar(n.galeria),
                n.soloMayoresEdad, n.visibleApp, n.estado, n.topeAdelanto, n.modoPedido(), GiroDto.Resumen.de(n.giro),
                n.creadoEn, patrocinado, categorias, tiposEncargo, n.modulosActivos());
    }
}
