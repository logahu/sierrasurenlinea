import { activo, describirUnidad, enlacesNavegacion, minutosDesde, pasoDe } from './viaje';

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
});
