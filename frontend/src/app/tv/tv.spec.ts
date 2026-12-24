import { CitaTv, ViajeTv, columnas, dentroDeHorario, estadoUnidad, horaLegible, lleva, viajesEnOrden } from './tv.model';

const cita = (inicio: string, fin: string, atendida = false): CitaTv => ({
  inicio: `2026-12-23T${inicio}:00`, fin: `2026-12-23T${fin}:00`, cliente: 'Ana R.', servicio: 'Corte', confirmada: true, atendida,
});
const viaje = (folio: string, estado: ViajeTv['estado'], segundos: number): ViajeTv =>
  ({ folio, estado, segundos, origen: 'Centro', destino: 'Terminal', unidad: null, chofer: null, ofrecidoA: null });

describe('Pantallas para TV', () => {
  it('muestra la cita en curso y las que siguen; las pasadas solo se cuentan', () => {
    const [ana, luis] = columnas([
      { nombre: 'Ana', citas: [cita('09:00', '10:00'), cita('10:00', '11:00', true), cita('10:15', '11:00'), cita('12:00', '13:00')] },
      { nombre: 'Luis', citas: ['11', '12', '13', '14', '15', '16', '17'].map((h) => cita(`${h}:00`, `${h}:30`)) },
    ], '2026-12-23T10:30:00');
    expect(ana.pasadas).toBe(2);
    expect(ana.citas.map((c) => c.enCurso)).toEqual([true, false]);
    expect(luis.citas.length).toBe(5);
    expect(luis.mas).toBe(2);
  });

  it('pone primero al viaje que lleva más tiempo esperando chofer', () => {
    const v = [viaje('A', 'A_BORDO', 900), viaje('B', 'SOLICITADO', 20), viaje('C', 'ASIGNADO', 60), viaje('D', 'SOLICITADO', 200)];
    expect(viajesEnOrden(v).map((x) => x.folio)).toEqual(['D', 'B', 'C', 'A']);
  });

  it('dice cómo está cada unidad', () => {
    const u = { numero: '1', chofer: 'Luis R.', enViaje: null };
    expect(estadoUnidad({ ...u, estado: 'EN_SERVICIO' }).texto).toBe('Libre');
    expect(estadoUnidad({ ...u, estado: 'EN_SERVICIO', enViaje: 'T-1' }).clase).toBe('azul');
    expect(estadoUnidad({ ...u, estado: 'OCUPADO' })).toEqual({ texto: 'Ocupado', clase: 'azul' });
    expect(estadoUnidad({ ...u, estado: 'SIN_LISTA' }).texto).toBe('Sin llegar');
  });

  it('fuera del horario deja de consultar seguido', () => {
    expect(dentroDeHorario('2026-12-23T09:15:00', '10:00', '19:00')).toBe(true);
    expect(dentroDeHorario('2026-12-23T08:59:00', '10:00', '19:00')).toBe(false);
    expect(dentroDeHorario('2026-12-23T20:01:00', '10:00', '19:00')).toBe(false);
  });

  it('escribe horas y tiempos como se dicen', () => {
    expect(horaLegible('2026-12-23T16:05:00')).toBe('4:05 pm');
    expect(horaLegible('00:30')).toBe('12:30 am');
    expect(lleva(45)).toBe('45 s');
    expect(lleva(200)).toBe('3 min');
  });
});
