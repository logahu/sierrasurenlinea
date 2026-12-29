import { TipoNegocio } from '../catalogo/catalogo.model';

/** BASE y CHOFER: solo en los sitios de taxis (el presidente del sitio es su ENCARGADO). */
/** MAESTRO y CAJA: personal de una escuela (módulo escolar). */
export type Rol = 'DUENO' | 'ENCARGADO' | 'REPARTIDOR' | 'EMPLEADO' | 'BASE' | 'CHOFER' | 'MAESTRO' | 'CAJA';

export interface Usuario {
  id: number;
  /** Opcional: se puede entrar con el teléfono o con el correo. */
  correo: string | null;
  telefono: string | null;
  nombre: string;
  rol: Rol;
  negocioSlug: string | null;
  negocioNombre: string | null;
  activo: boolean;
  bloqueado: boolean;
  /** Creada con «Crear usuarios de prueba». */
  dePrueba?: boolean;
  creado?: string;
  /** Pedidos entregados (repartidores). */
  entregas?: number;
  /** Empleados: «Cortes, barba». */
  especialidades?: string | null;
  /** Aparece en la agenda de citas. */
  atiendeCitas?: boolean;
  /** Su negocio se pide por citas: la agenda es su página de inicio. */
  negocioConAgenda?: boolean;
  /** «avatar:flor», URL de su foto o null (iniciales). */
  avatar?: string | null;
  /** Su negocio es un sitio de taxis. */
  negocioTaxi?: boolean;
}

/** «Mi equipo» de un negocio: sus empleados y su encargado. */
export interface EquipoNegocio {
  empleados: Usuario[];
  encargado: Usuario | null;
}

export interface Profesional {
  id: number;
  nombre: string;
  especialidades: string | null;
  rol: Rol;
  avatar?: string | null;
}

export interface CitaAgenda {
  pedidoId: number;
  folio: string;
  estado: EstadoPedido;
  /** Hora local de Miahuatlán, sin zona: 2026-11-18T11:00:00 */
  inicio: string;
  fin: string;
  empleadoId: number | null;
  empleadoNombre: string | null;
  clienteNombre: string;
  clienteTelefono: string;
  servicios: string[];
  notas: string | null;
  prueba: boolean;
  /** Categoría del primer servicio (color en la agenda). */
  categoria?: string | null;
  /** Cae en un horario sin servicio: avisar al cliente y reprogramar. */
  sinServicio?: boolean;
  /** Lo que contestó el cliente al recordatorio de WhatsApp o en /cita/:token. */
  respuestaCliente?: 'CONFIRMADA' | 'CAMBIO' | 'CANCELADA' | null;
}

/** Días u horas sin servicio. Sin empleado = todo el negocio. */
export interface BloqueoAgenda {
  id: number;
  inicio: string;
  fin: string;
  empleadoId: number | null;
  empleadoNombre: string | null;
  motivo: string | null;
  citasAfectadas: number;
}

export interface NuevoBloqueo {
  fecha: string;
  /** Último día (días completos). */
  fechaFin?: string | null;
  /** De qué hora a qué hora, solo en `fecha`. Sin horas = todo el día. */
  horaInicio?: string | null;
  horaFin?: string | null;
  empleadoId?: number | null;
  motivo?: string | null;
  confirmar?: boolean;
}

/** Sin `bloqueo`: no se guardó porque hay citas (`afectadas`) y falta confirmar. */
export interface ResultadoBloqueo {
  bloqueo: BloqueoAgenda | null;
  afectadas: CitaAgenda[];
}

export interface AgendaPanel {
  negocioSlug: string;
  negocioNombre: string;
  /** El empleado solo ve las suyas. */
  soloMias: boolean;
  profesionales: Profesional[];
  citas: CitaAgenda[];
  /** Categorías del negocio en orden (fijan el color de cada una). */
  categorias?: string[];
  /** 1 = lunes … 7 = domingo; null = cerrado. */
  horario?: Record<string, [string, string] | null>;
  minutosCita?: number;
  /** Horarios sin servicio del rango. */
  bloqueos?: BloqueoAgenda[];
}

/** Horario de citas: 1 = lunes … 7 = domingo; null = cerrado. */
export interface ConfiguracionAgenda {
  activa: boolean;
  minutosCita: number;
  horario: Record<string, [string, string] | null>;
  /** Recordatorio por WhatsApp un día antes de cada cita. */
  recordatorios?: boolean;
}

/** Un servicio y cada cuántos días se invita al cliente a volver (null = sin aviso). */
export interface RetoqueServicio {
  productoId: number;
  servicio: string;
  categoria: string;
  dias: number | null;
}

/** Tablero de visitas y pedidos. */
export interface Tablero {
  dias: number;
  desde: string;
  hasta: string;
  /** Navegadores distintos. Opcionales: el backend puede tardar más en publicarse que el sitio. */
  visitantes?: number;
  visitantesPrevios?: number;
  /** Primer día en que se contaron visitantes. */
  visitantesDesde?: string | null;
  origenes?: { origen: string; visitantes: number }[];
  /** Páginas vistas. */
  visitas: number;
  visitasPrevias: number;
  pedidos: number;
  pedidosPrevios: number;
  entregados: number;
  cancelados: number;
  ventas: number;
  serie: { dia: string; visitas: number; pedidos: number }[];
  negocios: { slug: string; nombre: string; color: string; visitantes?: number; visitas: number; pedidos: number; entregados: number; ventas: number }[];
  productos: { id: number; nombre: string; negocioSlug: string; negocioNombre: string; visitas: number }[];
  paginas: { ruta: string; visitas: number }[];
}

/** Un renglón del historial de cambios. */
export interface RenglonHistorial {
  id: number;
  cuando: string;
  actorTipo: 'USUARIO' | 'CLIENTE' | 'SISTEMA';
  actorNombre: string;
  negocioSlug: string | null;
  negocioNombre: string | null;
  entidad: string;
  entidadId: number | null;
  accion: string;
  detalle: string | null;
}

export interface PaginaHistorial {
  renglones: RenglonHistorial[];
  hayMas: boolean;
}

/** Una foto subida a R2 y dónde se usa. */
export interface FotoAdmin {
  id: number;
  url: string;
  tipo: string;
  bytes: number;
  subida: string;
  subidaPor: string | null;
  usos: string[];
}

export interface FotosNegocio {
  fotos: FotoAdmin[];
  bytesEnUso: number;
  bytesSinUsar: number;
  borradas: number;
  bytesLiberados: number;
}

/** Cliente registrado en el sitio, visto desde el panel. */
/** Fila de «Crear usuarios de prueba». La contraseña solo llega una vez. */
export interface CuentaDePrueba {
  tipo: 'Cliente' | 'Encargado' | 'Repartidor' | 'Empleado' | 'Presidente' | 'Chofer' | 'Base' | 'Pasajero';
  nombre: string;
  telefono: string | null;
  contrasena: string | null;
  negocio: string | null;
  estado: string;
}

export interface ClienteAdmin {
  id: number;
  nombre: string;
  telefono: string;
  correo: string | null;
  direccion: string | null;
  activo: boolean;
  creado: string;
  ultimoAcceso: string | null;
  pedidos: number;
  /** Ve los negocios en pruebas; sus pedidos se marcan como prueba. */
  probador: boolean;
  dePrueba?: boolean;
}

export interface PaginaClientes {
  clientes: ClienteAdmin[];
  total: number;
  pagina: number;
  porPagina: number;
  conteos: { todos: number; probadores: number; dePrueba: number; sinAcceso: number };
}

export interface Sesion {
  token: string;
  /** Fecha ISO en que vence el token. */
  expira: string;
  usuario: Usuario;
}

export interface NegocioAdmin {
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
  atencionEnLocal?: boolean;
  colonia?: string | null;
  referencias?: string | null;
  /** Perfil de Google Maps y enlace para reseñas (opcionales). */
  googleMapsUrl?: string | null;
  googleResenasUrl?: string | null;
  /** Videos de YouTube (el panel recibe ids y acepta enlaces): presentación, fragmento en segundos y proceso. */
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
  lat?: number | null;
  lng?: number | null;
  soloMayoresEdad: boolean;
  /** true solo si es público (compatibilidad). */
  visible: boolean;
  /** PUBLICO, PRUEBAS u OCULTO. */
  estado: 'PUBLICO' | 'PRUEBAS' | 'OCULTO';
  /** Si se muestra dentro de la app de Google Play. */
  visibleApp: boolean;
  topeAdelanto: number | null;
  orden: number;
  productosActivos: number;
  /** Nombre del encargado activo, si tiene. */
  encargado: string | null;
  /** COMPRA, RENTA, CITA, COTIZA, INFORMES o null (Encarguitos). */
  modoPedido?: string | null;
  /** Cómo lo contactan sus clientes (junta tipo y modo de pedido). */
  forma?: FormaAtencion;
  agendaActiva?: boolean;
  /** Slug de su giro (su calle en la portada). */
  giro?: string | null;
  /** Minutos de cada bloque de la agenda. */
  minutosCita?: number;
  /** Módulos prendidos: agenda, whatsapp, taxis. Solo el administrador los cambia. */
  modulos?: Modulo[];
}

/** Cómo contactan los clientes al negocio (FormaDeAtencion en el backend). */
export type FormaAtencion = 'COMPRA' | 'RENTA' | 'CITA' | 'COTIZA' | 'INFORMES' | 'SERVICIO';

/** Módulos que se pueden prender por negocio (mismos nombres que en el backend). */
export type Modulo = 'agenda' | 'whatsapp' | 'taxis' | 'escolar';

/** Alta de un negocio desde «Mis negocios» (solo el administrador). Nace «en pruebas». */
export interface AltaNegocio {
  nombre: string;
  /** Dirección web (sierrasurenlinea.com.mx/<slug>); vacía = la sugiere el servidor. */
  slug: string | null;
  giro: string;
  /** Cómo lo contactan sus clientes; el servidor deriva de aquí el tipo y el modo de pedido. */
  forma: FormaAtencion;
  whatsapp: string;
  colorPrimario: string;
  modulos: Modulo[];
  /** Opcional: si viene, se da de alta al encargado con estos datos. */
  encargado: { nombre: string; telefono: string; correo: string | null; contrasena: string } | null;
}

/** Lo que se manda al guardar un negocio. */
export type NegocioEdicion = Pick<
  NegocioAdmin,
  'nombre' | 'eslogan' | 'descripcion' | 'whatsapp' | 'telefono' | 'direccion' | 'horario' | 'atencionEnLocal' | 'colonia' | 'referencias' | 'googleMapsUrl' | 'googleResenasUrl' | 'videoPresentacion' | 'videoInicio' | 'videoFin' | 'videosProceso' | 'instagram' | 'facebook' | 'videosInstagram' | 'lat' | 'lng' | 'colorPrimario' | 'topeAdelanto' | 'portadaUrl' | 'giro'
>;

export interface CategoriaAdmin {
  id: number;
  slug: string;
  nombre: string;
  descripcion: string | null;
  orden: number;
  /** Cuántos productos tiene (visibles y ocultos). */
  productos: number;
}

export interface ProductoAdmin {
  id: number;
  nombre: string;
  descripcion: string | null;
  precio: number;
  unidadPrecio: string | null;
  caracteristicas: string[];
  imagenUrl: string;
  galeria: string[];
  categoriaId: number;
  categoriaNombre: string;
  destacado: boolean;
  disponible: boolean;
  /** En negocios con agenda: cuántos bloques ocupa el servicio. */
  bloquesCita?: number;
}

export interface ProductoEdicion {
  nombre: string;
  descripcion: string;
  precio: number;
  unidadPrecio: string;
  caracteristicas: string[];
  categoriaId: number;
  destacado: boolean;
  disponible: boolean;
  /** Foto nueva; null = no cambia. */
  imagenUrl: string | null;
  /** Fotos adicionales en orden. */
  galeria: string[];
  /** En negocios con agenda: bloques que ocupa el servicio (1 a 8). */
  bloquesCita?: number;
}

export interface CategoriaEdicion {
  nombre: string;
  descripcion: string;
  orden?: number | null;
}

export type EstadoPedido = 'POR_PAGAR' | 'NUEVO' | 'ACEPTADO' | 'EN_CAMINO' | 'ENTREGADO' | 'CANCELADO';

export interface Pedido {
  id: number;
  folio: string;
  negocioSlug: string;
  negocioNombre: string;
  tipo: string;
  modo: 'MANDADO' | 'VIAJE' | 'COMIDA' | 'COMPRA' | 'RENTA' | 'CITA';
  clienteNombre: string;
  clienteTelefono: string;
  entregar: string;
  zona: string | null;
  totalEstimado: number | null;
  mensaje: string;
  estado: EstadoPedido;
  repartidorId: number | null;
  repartidorNombre: string | null;
  creado: string;
  actualizado: string;
  /** DOMICILIO o RECOGER (pasa al negocio). */
  entrega: 'DOMICILIO' | 'RECOGER';
  cuando: string | null;
  notas: string | null;
  /** Renglones del carrito (vacío en encargos). */
  lineas: LineaPedido[];
  /** Pedido de un cliente probador: no cuenta en el tablero. */
  prueba: boolean;
  /** Punto de entrega marcado en el mapa. */
  lat: number | null;
  lng: number | null;
  colonia?: string | null;
  /** El cliente la escribió en «Otra» (está en Colonias → Solicitudes). */
  coloniaOtra?: boolean;
  /** Citas con agenda: quién atiende y a qué hora. */
  empleadoNombre?: string | null;
  citaInicio?: string | null;
}

export interface ColoniaAdmin {
  id: number;
  nombre: string;
  tipo: string;
  codigoPostal: string | null;
  /** Nombre de la tarifa de Encarguitos. */
  zona: string | null;
  estado: 'ACTIVA' | 'SOLICITADA';
  origen: 'SEPOMEX' | 'ADMIN' | 'CLIENTE';
  solicitudes: number;
  creada: string;
  pedidos: number;
}

export interface DatosColonia {
  nombre: string;
  tipo: string;
  codigoPostal: string;
  zona: string;
}

export interface LineaPedido {
  nombre: string;
  cantidad: number;
  precioUnitario: number;
  unidad: string | null;
  subtotal: number;
  /** Comida: para quién es, opciones elegidas y nota. */
  persona?: string | null;
  detalle?: string | null;
  nota?: string | null;
}

/** Banner de publicidad como lo ve el panel (solo el dueño). */
export interface AnuncioAdmin {
  id: number;
  titulo: string;
  texto: string | null;
  imagenUrl: string | null;
  enlace: string | null;
  negocioSlug: string | null;
  negocioNombre: string | null;
  colorFondo: string | null;
  posicion: 'PORTADA_ARRIBA' | 'DIRECTORIO';
  /** 2026-11-17; null = sin límite. */
  inicio: string | null;
  fin: string | null;
  activo: boolean;
  orden: number;
  /** Activo y dentro de sus fechas hoy. */
  vigente: boolean;
  /** Veces que lo tocaron. */
  clics: number;
}

export type AnuncioEdicion = Omit<AnuncioAdmin, 'id' | 'negocioNombre' | 'vigente' | 'clics'>;

// ---- Cobros en línea (Mercado Pago, directo a la cuenta del negocio)

export interface ConfiguracionCobros {
  /** El servidor tiene configurados los cobros. */
  disponible: boolean;
  /** Sin app de Mercado Pago: los pagos se simulan (desarrollo). */
  simulado: boolean;
  conectado: boolean;
  cuenta: string | null;
  anticipoActivo: boolean;
  anticipoMonto: number | null;
  anticipoMinutos: number;
  msiActivo: boolean;
  msiMinimo: number | null;
  msiPlazos: number[];
  politica: string | null;
}

export type EdicionCobros = Omit<ConfiguracionCobros, 'disponible' | 'simulado' | 'conectado' | 'cuenta'>;

export type EstadoPago = 'PENDIENTE' | 'APROBADO' | 'VENCIDO' | 'CANCELADO' | 'REEMBOLSADO';

export interface PagoAdmin {
  id: number;
  token: string;
  tipo: 'ANTICIPO' | 'TRATAMIENTO';
  concepto: string;
  monto: number;
  clienteNombre: string;
  clienteTelefono: string | null;
  estado: EstadoPago;
  forma: string | null;
  cuotas: number | null;
  /** Se pagó después de vencer (la cita ya se había liberado). */
  tarde: boolean;
  prueba: boolean;
  creado: string;
  pagado: string | null;
  vence: string;
  folio: string | null;
  enlace: string;
}

export interface NuevoCobro {
  clienteNombre: string;
  clienteTelefono: string | null;
  concepto: string;
  monto: number;
  soloUnPago: boolean;
}

/** Un punto de la lista «qué falta» de la recepcionista (EstadoRecepcionista en el backend). */
export interface PuntoRecepcionista {
  clave: 'SERVICIOS' | 'EQUIPO' | 'HORARIOS' | 'DIRECCION' | 'AVISOS' | 'SERVIDOR_META' | 'SERVIDOR_IA' | 'NUMERO' | 'MENSAJES';
  listo: boolean;
  obligatorio: boolean;
}

/** Recepcionista de WhatsApp de un negocio. */
export interface ConfiguracionRecepcionista {
  prendida: boolean;
  /** «Phone number ID» de Meta; null = sin conectar. */
  phoneNumberId: string | null;
  trato: 'TU' | 'USTED';
  reglas: string | null;
  puntos: PuntoRecepcionista[];
}
