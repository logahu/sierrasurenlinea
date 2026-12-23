import { NegocioAdmin } from './admin.model';
import { GrupoMenu, OpcionMenu } from './menu-panel';
import { seccionDeRuta, seccionesDe } from './negocios/secciones';

export interface OpcionLateral extends Pick<OpcionMenu, 'texto' | 'ruta' | 'contador'> {
  parametros?: Record<string, string>;
  activa: boolean;
}

export interface GrupoLateral {
  titulo: string;
  opciones: OpcionLateral[];
}

/**
 * El menú lateral de escritorio: el del panel con las secciones del negocio en el lugar de
 * «Negocios», para que haya un solo menú. El administrador conserva «Mis negocios» para cambiar de uno a otro.
 */
export function menuLateral(
  menu: GrupoMenu[],
  negocio: Pick<NegocioAdmin, 'slug' | 'tipo' | 'modoPedido' | 'modulos' | 'agendaActiva'> | null,
  url: string,
  esDueno: boolean,
): GrupoLateral[] {
  const ruta = url.split(/[?#]/)[0];
  const coincide = (o: OpcionMenu) => ruta === o.ruta || (!o.exacta && ruta.startsWith(o.ruta + '/'));
  const base = negocio ? `/admin/negocios/${negocio.slug}` : null;

  return menu.flatMap((g): GrupoLateral[] => {
    const esNegocios = g.titulo === 'Negocios' && !!negocio;
    const grupo: GrupoLateral = {
      titulo: g.titulo,
      opciones: g.opciones.map((o) => ({ texto: o.texto, ruta: o.ruta, contador: o.contador, activa: !esNegocios && coincide(o) })),
    };
    if (!esNegocios || !negocio || !base) return [grupo];

    const secciones = seccionesDe(negocio);
    const abierta = seccionDeRuta(secciones, negocio.slug, url);
    const [resumen, ...resto] = secciones.map((s) => ({
      titulo: s.titulo ?? 'Negocio',
      opciones: s.enlaces.map((e) => ({ texto: e.texto, ruta: [base, ...e.ruta].join('/'), activa: e.seccion === abierta })),
    }));
    return [
      { ...resumen, opciones: [...(esDueno ? grupo.opciones : []), ...resumen.opciones] },
      ...resto,
      ...(esDueno
        ? [{
            titulo: 'Más del negocio',
            opciones: [
              { texto: 'Encargado', ruta: '/admin/usuarios', parametros: { negocio: negocio.slug }, activa: false },
              { texto: 'Actividad', ruta: '/admin/historial', parametros: { negocio: negocio.slug }, activa: false },
            ],
          }]
        : []),
    ];
  });
}
