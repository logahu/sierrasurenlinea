import { diasParaVencer, etiquetaUnidad, indicadoresBase, textoAlerta, textoRuta } from './taxis-page';
import { textoSosEnviado } from '../../catalogo/boton-sos';
import { tramosDeRuta } from '../../mapa/mapa-viaje';
import { menuDe } from '../menu-panel';

describe('panel del sitio de taxis', () => {
  it('etiqueta de la unidad y días para que venza la licencia', () => {
    expect(etiquetaUnidad({ numero: '7', placas: 'ABC-123-A', modelo: null })).toBe('Unidad 7 · ABC-123-A');
    expect(diasParaVencer('2026-12-31', '2026-12-01')).toBe(30);
    expect(diasParaVencer('2026-11-30', '2026-12-01')).toBe(-1);
    expect(diasParaVencer(null, '2026-12-01')).toBeNull();
  });

  it('la base ve su sitio y el chofer su turno; ninguno ve Pedidos', () => {
    const textos = (rol: 'BASE' | 'CHOFER') =>
      menuDe({ rol, negocioSlug: 'sitio-azteca', veAgenda: false, veTianguis: false, veSitioTaxi: rol === 'BASE' })
        .flatMap((g) => g.opciones.map((o) => o.texto + ' ' + o.ruta));
    expect(textos('BASE')).toContain('Mi sitio /admin/negocios/sitio-azteca/taxis');
    expect(textos('BASE').some((t) => t.startsWith('Pedidos'))).toBe(false);
    expect(textos('CHOFER')).toContain('Mi turno /admin/mi-turno');
    expect(textos('CHOFER').some((t) => t.startsWith('Pedidos'))).toBe(false);
  });

  it('indicadores de la base: en espera, libres, en viaje, en pausa y programados', () => {
    const chofer = { id: 1 } as never;
    const fila = (estado: string, enViaje: string | null = null) => ({ chofer, dia: { estado } as never, enViaje });
    expect(
      indicadoresBase(
        { activos: [{ estado: 'SOLICITADO' }, { estado: 'ASIGNADO' }], programados: [{}] },
        [fila('EN_SERVICIO'), fila('EN_SERVICIO', 'SIT-1'), fila('OCUPADO'), fila('COMIDA'), fila('PERMISO'), fila('FALTA'), { chofer: null, dia: null, enViaje: null }],
      ),
    ).toEqual({ esperan: 1, programados: 1, libres: 1, enViaje: 1, ocupados: 1, pausa: 2 });
    expect(indicadoresBase(undefined, undefined).libres).toBe(0);
  });

  it('recorrido del viaje: tramos a recoger y a bordo, unidos, y su leyenda', () => {
    const p = (lat: number, aBordo: boolean) => ({ lat, lng: -96.59, aBordo });
    const tramos = tramosDeRuta([p(1, false), p(2, false), p(3, true), p(4, true)]);
    expect(tramos.map((t) => [t.aBordo, t.puntos.map((x) => x.lat)])).toEqual([[false, [1, 2]], [true, [2, 3, 4]]]);
    // Un solo punto no hace línea; uno a bordo justo después sí se une al anterior.
    expect(tramosDeRuta([p(1, false)])).toEqual([]);
    expect(tramosDeRuta([p(1, false), p(2, true)]).map((t) => t.aBordo)).toEqual([true]);

    const r = { kmABordo: 3.4, puntos: [
      { lat: 1, lng: 1, aBordo: false, registrado: '2026-12-28T16:05:00Z' },
      { lat: 1, lng: 1, aBordo: true, registrado: '2026-12-28T16:32:00Z' }] };
    expect(textoRuta(r)).toBe('de 10:05 a 10:32 · 3.4 km a bordo');
    expect(textoRuta({ ...r, kmABordo: null })).toBe('de 10:05 a 10:32');
    expect(textoRuta({ puntos: [], kmABordo: null })).toBe('');
  });

  it('SOS: lo que ve la base y el aviso de alerta enviada', () => {
    const ahora = new Date('2026-12-28T16:10:00Z').getTime();
    const a = { origen: 'Centro', destino: 'Universitaria', chofer: 'Juan Pérez', creada: '2026-12-28T16:08:00Z',
      ubicacionDe: '2026-12-28T16:09:50Z', lat: 16.33 };
    expect(textoAlerta(a, ahora)).toBe('Centro → Universitaria · Chofer: Juan Pérez · activada hace 2 min · ubicación de hace 10 s');
    expect(textoAlerta({ ...a, chofer: null, ubicacionDe: '2026-12-28T16:05:00Z' }, ahora))
      .toBe('Centro → Universitaria · activada hace 2 min · ubicación de hace 5 min');
    expect(textoAlerta({ ...a, lat: null }, ahora)).toContain('sin ubicación');
    expect(textoSosEnviado({ creada: '2026-12-28T04:41:00Z' })).toBe('Alerta enviada a la base del sitio a las 22:41.');
  });
});
