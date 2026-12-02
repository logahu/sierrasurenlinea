import { activo, cuandoTexto, describirUnidad, enlacesNavegacion, minutosDesde, pasoDe, problemaHora, programadoIso } from './viaje';

describe('viajes en taxi', () => {
  it('avance del viaje', () => {
    expect(pasoDe('SOLICITADO')).toBe(0);
    expect(pasoDe('A_BORDO')).toBe(3);
    expect(pasoDe('CANCELADO')).toBe(-1);
    expect(activo('LLEGO')).toBe(true);
    expect(activo('TERMINADO')).toBe(false);
    expect(minutosDesde('2026-12-01T20:00:00Z', Date.parse('2026-12-01T20:07:59Z'))).toBe(7);
  });

  it('unidad y cómo llegar', () => {
    expect(describirUnidad({ id: 1, numero: '7', placas: 'ABC-1', modelo: null, color: 'Naranja', activa: true, titular: null }))
      .toBe('Unidad 7 · ABC-1 · Naranja');
    const punto = enlacesNavegacion('Centro', 16.3285, -96.5962);
    expect(punto.google).toContain('destination=16.3285,-96.5962');
    expect(punto.waze).toContain('ll=16.3285,-96.5962');
    const colonia = enlacesNavegacion('Barrio de San José');
    expect(decodeURIComponent(colonia.google)).toContain('Barrio de San José, Miahuatlán de Porfirio Díaz, Oaxaca');
  });

  it('viajes programados: hora de Miahuatlán y reglas', () => {
    const iso = programadoIso('2026-12-02', '05:30')!;
    expect(iso).toBe('2026-12-02T11:30:00.000Z');
    expect(cuandoTexto(iso)).toContain('05:30');
    expect(programadoIso('2026-12-02', '5:30')).toBeNull();
    const ahora = Date.parse('2026-12-01T18:00:00Z'); // 12:00 en Miahuatlán
    expect(problemaHora(programadoIso('2026-12-01', '12:20'), '12:20', ahora)).toContain('30 minutos');
    expect(problemaHora(programadoIso('2026-12-01', '12:40'), '12:40', ahora)).toBeNull();
    expect(problemaHora(programadoIso('2026-12-01', '22:30'), '22:30', ahora)).toContain('06:00 a 22:00');
    expect(problemaHora(programadoIso('2026-12-09', '10:00'), '10:00', ahora)).toContain('7 días');
    expect(activo('PROGRAMADO')).toBe(true);
    expect(pasoDe('PROGRAMADO')).toBe(-1);
  });
});
