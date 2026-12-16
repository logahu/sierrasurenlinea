export type TipoNegocio = 'VENTA' | 'RENTA' | 'SERVICIO';
/** PUBLICO: lo ven todos · PRUEBAS: solo los probadores · OCULTO: nadie (solo el panel). */
export type EstadoNegocio = 'PUBLICO' | 'PRUEBAS' | 'OCULTO';
/** COMPRA: domicilio o recoger · RENTA: fecha del evento · CITA: ver el producto en persona. */
export type ModoPedido = 'COMPRA' | 'RENTA' | 'CITA';
/**
 * Cómo se pide en un negocio: con carrito (ModoPedido), COTIZA (trabajos con fotos y precio por
 * WhatsApp) o INFORMES (lo que ofrece, con precio de referencia; se piden informes por WhatsApp).
 */
export type ModoNegocio = ModoPedido | 'COTIZA' | 'INFORMES';

/** Giro de un negocio = una calle de la portada (Flores y regalos, Belleza…). */
export interface GiroResumen {
  slug: string;
  nombre: string;
  /** flor, belleza, fiesta, bebida, comida, auto, moto. */
  icono?: string | null;
}

export interface Giro extends GiroResumen {
  /** flor, belleza, fiesta, bebida, comida, auto, moto (el dibujo se pinta en el sitio). */
  icono: string | null;
  orden: number;
  /** Negocios que puede ver quien pregunta. */
  negocios: number;
}

/** PORTADA_ARRIBA: banner de la portada · DIRECTORIO: patrocina un negocio (su tarjeta va primero). */
export type PosicionAnuncio = 'PORTADA_ARRIBA' | 'DIRECTORIO';

/** Banner de publicidad vigente (siempre lleva la etiqueta «Publicidad»). */
export interface Anuncio {
  id: number;
  titulo: string;
  texto: string | null;
  imagenUrl: string | null;
  /** Ruta del sitio (/turamohoy) o URL https://; null = no lleva a ningún lado. */
  enlace: string | null;
  negocioSlug: string | null;
  colorFondo: string | null;
  posicion: PosicionAnuncio;
}

export interface Categoria {
  id: number;
  negocioSlug: string;
  slug: string;
  nombre: string;
  descripcion: string | null;
}

export interface Negocio {
  id: number;
  slug: string;
  nombre: string;
  eslogan: string | null;
  descripcion: string | null;
  tipo: TipoNegocio;
  colorPrimario: string;
  portadaUrl: string;
  whatsapp: string;
  telefono: string | null;
  direccion: string | null;
  horario: string | null;
  /** true = tiene local para visitas; false = «Atención solo en línea» (sin dirección ni mapa). */
  atencionEnLocal?: boolean;
  /** Citas con horarios libres (ver ElegirHorario). */
  agendaActiva?: boolean;
  /** Módulos prendidos (agenda, whatsapp, taxis): deciden qué pantallas se muestran. */
  modulos?: string[];
  colonia?: string | null;
  referencias?: string | null;
  /** Perfil en Google Maps («Ver en Google Maps») y enlace para calificar («Déjanos tu reseña»). */
  googleMapsUrl?: string | null;
  googleResenasUrl?: string | null;
  lat?: number | null;
  lng?: number | null;
  soloMayoresEdad: boolean;
  /** Si se muestra dentro de la app de Google Play (en la web siempre). */
  visibleApp?: boolean;
  /** PUBLICO; o PRUEBAS si quien lo ve es un probador (el público no lo recibe). */
  estado?: EstadoNegocio;
  /** Cómo se piden sus productos en línea; null en servicios (Encarguitos). */
  modoPedido?: ModoNegocio | null;
  /** Videos de YouTube (ids): presentación con el fragmento que se repite (segundos) y «Así trabajamos». */
  videoPresentacion?: string | null;
  videoInicio?: number | null;
  videoFin?: number | null;
  videosProceso?: string[];
  /** Redes: usuario de Instagram (sin @), página de Facebook y códigos de videos de Instagram. */
  instagram?: string | null;
  facebook?: string | null;
  videosInstagram?: string[];
  /** Fotos del carrusel de su página. */
  galeria?: string[];
  /** Solo servicios: cuánto adelanta el repartidor, en MXN. */
  topeAdelanto?: number | null;
  /** Su giro en la portada. */
  giro?: GiroResumen | null;
  /** Fecha de alta (ISO, hora de Miahuatlán): etiqueta «Nuevo» y orden «Nuevos». */
  creadoEn?: string | null;
  /** Tiene un patrocinio vigente en el directorio: va primero con «Patrocinado». */
  patrocinado?: boolean;
  /** Vacío en el listado; con datos en el detalle de un negocio. */
  categorias: Categoria[];
  /** Solo servicios (Encarguitos): tarjetas de "Tu lista del mandado". */
  tiposEncargo?: TipoEncargo[];
}

export type ModoEncargo = 'MANDADO' | 'VIAJE' | 'COMIDA';
export type IconoEncargo = 'bolsa' | 'caja' | 'recibo' | 'estrella' | 'moto' | 'pastilla' | 'llave' | 'plato';

/** Una opción de ¿Qué necesitas? (se edita desde el panel). */
export interface TipoEncargo {
  id: number | string;
  titulo: string;
  ayuda: string | null;
  ejemplo: string | null;
  /** Etiqueta del punto de inicio: "Dónde comprar", "Dónde te recogemos"... */
  etiquetaRecoger: string;
  recogerObligatorio: boolean;
  /** Si implica pagar algo además del envío: pregunta quién paga la compra. */
  manejaDinero: boolean;
  modo: ModoEncargo;
  icono: IconoEncargo;
  /** Sin "lo antes posible": solo con hora reservada. */
  soloProgramado: boolean;
  orden?: number;
  visible?: boolean;
}

export interface Producto {
  id: number;
  nombre: string;
  descripcion: string | null;
  precio: number;
  /** "por día", "por evento"... o null si es precio de venta. */
  unidadPrecio: string | null;
  caracteristicas: string[];
  /** Fotos adicionales, después de la principal. */
  galeria?: string[];
  imagenUrl: string;
  negocioSlug: string;
  negocioNombre: string;
  categoriaSlug: string;
  categoriaNombre: string;
  destacado: boolean;
  /** En negocios con agenda: cuántos bloques de la agenda ocupa el servicio. */
  bloquesCita?: number;
}

/** Encarguitos: lugar de comida con su menú. */
export interface Restaurante {
  id: number;
  nombre: string;
  descripcion: string | null;
  horario: string | null;
  direccion: string | null;
  imagenUrl: string | null;
  orden: number;
  visible: boolean;
  platillos: Platillo[];
}

export interface Platillo {
  id: number;
  nombre: string;
  descripcion: string | null;
  precio: number;
  imagenUrl: string | null;
  orden: number;
  disponible: boolean;
  /** Grupos de opciones («Carne: elige 1», «Extras»…). Vacío = se pide tal cual. */
  opciones?: GrupoOpciones[];
}

export interface OpcionPlatillo {
  nombre: string;
  /** Lo que se suma al precio del platillo. */
  precio: number;
  disponible: boolean;
}

export interface GrupoOpciones {
  nombre: string;
  /** false = elige una; true = puede elegir varias (hasta «maximo», si hay). */
  multiple: boolean;
  obligatorio: boolean;
  maximo: number | null;
  opciones: OpcionPlatillo[];
}
