import { esTaxi } from '../../catalogo/taxi';
import { NegocioAdmin } from '../admin.model';
import { textosDeNegocio } from '../catalogo/textos';

/** Sección del negocio que está abierta. */
export type SeccionNegocio =
  | 'resumen' | 'catalogo' | 'lista' | 'comida' | 'categorias' | 'fotos' | 'equipo' | 'recepcionista'
  | 'identidad' | 'contacto' | 'google' | 'datos' | 'cobros' | 'cobros-config' | 'lealtad' | 'qr' | 'taxis'
  | 'escolar' | 'escolar-alumnos' | 'escolar-cobranza' | 'escolar-en-linea' | 'escolar-materias' | 'escolar-calificaciones'
  | 'escolar-asistencia' | 'escolar-personal' | 'escolar-circulares';

export interface Enlace {
  texto: string;
  /** Segmentos después de /admin/negocios/:slug. */
  ruta: string[];
  seccion: SeccionNegocio;
  queryParams?: Record<string, string>;
}

/** Las de una escuela, con los grupos de su demo; van primero porque es lo de todos los días. */
const SECCIONES_ESCUELA: { titulo: string; enlaces: Enlace[] }[] = [
  {
    titulo: 'Alumnos',
    enlaces: [
      { texto: 'Alumnos', ruta: ['escolar', 'alumnos'], seccion: 'escolar-alumnos' },
      { texto: 'Niveles, ciclos y grupos', ruta: ['escolar'], seccion: 'escolar' },
    ],
  },
  {
    titulo: 'Académico',
    enlaces: [
      { texto: 'Calificaciones', ruta: ['escolar', 'calificaciones'], seccion: 'escolar-calificaciones' },
      { texto: 'Asistencia', ruta: ['escolar', 'asistencia'], seccion: 'escolar-asistencia' },
      { texto: 'Materias y periodos', ruta: ['escolar', 'materias'], seccion: 'escolar-materias' },
    ],
  },
  {
    titulo: 'Cobranza',
    enlaces: [
      { texto: 'Cobranza y caja', ruta: ['escolar', 'cobranza'], seccion: 'escolar-cobranza' },
      { texto: 'Pagos en línea', ruta: ['escolar', 'pagos-en-linea'], seccion: 'escolar-en-linea' },
    ],
  },
  { titulo: 'Comunicación', enlaces: [{ texto: 'Circulares', ruta: ['escolar', 'circulares'], seccion: 'escolar-circulares' }] },
  { titulo: 'Personal', enlaces: [{ texto: 'Maestros y caja', ruta: ['escolar', 'personal'], seccion: 'escolar-personal' }] },
];

/** Las secciones de un negocio, agrupadas como en el menú lateral del negocio. */
export function seccionesDe(
  n: (Pick<NegocioAdmin, 'tipo' | 'modoPedido'> & { agendaActiva?: boolean } & { modulos?: string[] }) | undefined,
): { titulo: string | null; enlaces: Enlace[] }[] {
  const taxi = esTaxi(n);
  const textos = textosDeNegocio(n);
  // Mandados (Encarguitos); los sitios de taxis también son servicio, pero sin lista del mandado ni comida.
  const servicio = n?.tipo === 'SERVICIO' && !taxi;
  const grupos: { titulo: string | null; enlaces: Enlace[] }[] = [
    { titulo: null, enlaces: [{ texto: 'Resumen', ruta: [], seccion: 'resumen' }] },
    ...(n?.modulos?.includes('escolar') ? SECCIONES_ESCUELA : []),
    {
      titulo: 'Lo que ofrece',
      enlaces: [
        { texto: textos.plural, ruta: ['catalogo'], seccion: 'catalogo' },
        ...(servicio
          ? [
              { texto: 'Lista del mandado', ruta: ['lista-del-mandado'], seccion: 'lista' as const },
              { texto: 'Comida', ruta: ['comida'], seccion: 'comida' as const },
            ]
          : []),
        { texto: 'Categorías', ruta: ['categorias'], seccion: 'categorias' },
        { texto: 'Fotos', ruta: ['fotos'], seccion: 'fotos' },
      ],
    },
    {
      titulo: 'Cómo atiende',
      enlaces: servicio
        ? []
        : [
            { texto: n?.modoPedido === 'CITA' ? 'Horario de citas y equipo' : 'Equipo', ruta: ['equipo'], seccion: 'equipo' },
            // La recepcionista trabaja sobre la agenda de citas.
            ...(n?.modoPedido === 'CITA'
              ? [{ texto: 'Recepcionista de WhatsApp', ruta: ['recepcionista'], seccion: 'recepcionista' as const }]
              : []),
          ],
    },
    {
      // Cobros en línea: negocios con citas (anticipo y enlaces de pago) y escuelas (colegiaturas desde el portal).
      titulo: 'Cobros en línea',
      enlaces: n?.modoPedido === 'CITA' || n?.modulos?.includes('escolar')
        ? [
            { texto: 'Cobrar y pagos', ruta: ['cobros'], seccion: 'cobros' as const },
            { texto: 'Configuración de cobros', ruta: ['cobros', 'configuracion'], seccion: 'cobros-config' as const },
          ]
        : [],
    },
    ...(taxi
      ? [{
          titulo: 'Sitio de taxis',
          enlaces: [{ texto: 'Unidades, choferes y chofer del día', ruta: ['taxis'], seccion: 'taxis' as const }],
        }]
      : []),
    {
      // Programa de lealtad: cualquier negocio lo puede activar o apagar.
      titulo: 'Clientes',
      enlaces: [
        { texto: 'Programa de lealtad', ruta: ['lealtad'], seccion: 'lealtad' },
        { texto: 'Códigos QR', ruta: ['qr'], seccion: 'qr' },
      ],
    },
    {
      titulo: 'Datos del negocio',
      enlaces: [
        { texto: 'Identidad y apariencia', ruta: ['datos', 'identidad'], seccion: 'identidad' },
        { texto: servicio ? 'Contacto y mandados' : taxi ? 'Contacto y base' : 'Contacto y ubicación', ruta: ['datos', 'contacto'], seccion: 'contacto' },
        { texto: 'Google, redes y videos', ruta: ['datos', 'google'], seccion: 'google' },
      ],
    },
  ];
  return grupos.filter((g) => g.enlaces.length);
}


/**
 * La sección que corresponde a una dirección del panel: la ruta más larga que coincide. Al editar
 * un producto sigue marcado el catálogo.
 */
export function seccionDeRuta(grupos: { enlaces: Enlace[] }[], slug: string, url: string): SeccionNegocio | null {
  const base = `/admin/negocios/${slug}`;
  const ruta = url.split(/[?#]/)[0];
  if (ruta !== base && !ruta.startsWith(base + '/')) return null;
  const resto = ruta.slice(base.length + 1).replace(/^productos(\/|$)/, 'catalogo$1');
  const candidatas = grupos
    .flatMap((g) => g.enlaces)
    .filter((e) => {
      const r = e.ruta.join('/');
      return r === '' ? resto === '' : resto === r || resto.startsWith(r + '/');
    })
    .sort((x, y) => y.ruta.length - x.ruta.length);
  return candidatas[0]?.seccion ?? null;
}
