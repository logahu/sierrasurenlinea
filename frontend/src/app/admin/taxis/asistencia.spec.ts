import { conteo, detalleDia, hora, minutosOcupado, minutosParaRegresar, serviciosPorFuera, textoAccion } from './asistencia';
import { EstadoDia, FilaLista } from './taxis.api';

const dia = (d: Partial<EstadoDia>): EstadoDia => ({
  estado: 'SIN_LISTA', desde: null, motivo: null, comidaUsada: false, comidaVence: null, minutosExcedidos: 0, movimientos: [], ...d,
});

describe('pase de lista de taxis', () => {
  it('la hora va en la de Miahuatlán', () => {
    expect(hora('2026-12-01T20:05:00Z')).toBe('14:05');
  });

  it('cuenta regresiva de la hora de comida', () => {
    const vence = '2026-12-01T21:00:00Z';
    expect(minutosParaRegresar(vence, Date.parse('2026-12-01T20:48:00Z'))).toBe(12);
    expect(minutosParaRegresar(vence, Date.parse('2026-12-01T21:10:00Z'))).toBe(-10);
    const comiendo = dia({ estado: 'COMIDA', desde: '2026-12-01T20:00:00Z', comidaVence: vence });
    expect(detalleDia(comiendo, Date.parse('2026-12-01T20:48:00Z'))).toBe('Comiendo desde las 14:00 · regresa a las 15:00 (faltan 12 min)');
    expect(detalleDia(comiendo, Date.parse('2026-12-01T21:10:00Z'))).toContain('se pasó 10 min');
  });

  it('textos del permiso y de los botones', () => {
    expect(detalleDia(dia({ estado: 'PERMISO', desde: '2026-12-01T17:30:00Z', motivo: 'Banco' }), 0)).toBe('Permiso desde las 11:30: Banco');
    expect(textoAccion('LLEGADA', 'SIN_LISTA')).toBe('Presente');
    expect(textoAccion('LLEGADA', 'FALTA')).toBe('Llegó tarde');
    expect(textoAccion('REGRESO', 'COMIDA')).toBe('Reactivar servicio');
  });

  it('ocupado: minutos, motivo y servicios por fuera de la app', () => {
    const d = dia({ estado: 'OCUPADO', desde: '2026-12-01T17:30:00Z', motivo: 'Me hizo la parada' });
    const ahora = Date.parse('2026-12-01T17:51:30Z');
    expect(minutosOcupado(d, ahora)).toBe(21);
    expect(minutosOcupado(dia({ estado: 'EN_SERVICIO', desde: d.desde }), ahora)).toBe(0);
    expect(detalleDia(d, ahora)).toBe('Ocupado desde las 11:30 (21 min): Me hizo la parada');
    expect(textoAccion('REGRESO', 'OCUPADO')).toBe('Marcar libre');
    const m = (tipo: 'OCUPADO' | 'REGRESO') => ({ tipo, hora: d.desde!, motivo: null, unidad: null, registradoPor: null });
    const f = { unidad: null, chofer: null, confirmado: false, acciones: [], enViaje: null };
    expect(serviciosPorFuera([{ ...f, dia: dia({ movimientos: [m('OCUPADO'), m('REGRESO'), m('OCUPADO')] }) }, { ...f, dia: null }])).toBe(2);
  });

  it('cuenta choferes por estado', () => {
    const fila = (estado: EstadoDia['estado'] | null): FilaLista =>
      ({ unidad: null, chofer: null, confirmado: false, dia: estado ? dia({ estado }) : null, acciones: [], enViaje: null });
    const c = conteo([fila('EN_SERVICIO'), fila('EN_SERVICIO'), fila('COMIDA'), fila('FALTA'), fila(null)]);
    expect(c.EN_SERVICIO).toBe(2);
    expect(c.COMIDA).toBe(1);
    expect(c.FALTA).toBe(1);
    expect(c.SIN_LISTA).toBe(0);
  });
});
