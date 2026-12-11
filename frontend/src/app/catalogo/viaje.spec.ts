import { Disponibles, activo, cuandoTexto, describirUnidad, enlacesNavegacion, marcasLibres, minutosDesde, pasoDe, problemaHora, programadoIso } from './viaje';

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

  it('mapa de taxis libres: filtro por sitio y color de cada sitio', () => {
    const d: Disponibles = {
      metros: 250,
      sitios: [
        { slug: 'sitio-azteca', nombre: 'Sitio Azteca', color: '#e8590c', libres: 3 },
        { slug: 'sitio-libertad', nombre: 'Sitio Libertad', color: '#1971c2', libres: 1 },
      ],
      taxis: [
        { sitio: 'sitio-azteca', lat: 16.33125, lng: -96.59625, taxis: 2 },
        { sitio: 'sitio-azteca', lat: 16.32875, lng: -96.59375, taxis: 1 },
        { sitio: 'sitio-libertad', lat: 16.33375, lng: -96.59875, taxis: 1 },
      ],
    };
    const todos = marcasLibres(d, '');
    expect(todos.length).toBe(3);
    expect(todos[0]).toEqual(expect.objectContaining({ tipo: 'taxi', color: '#e8590c', etiqueta: '×2',
      detalle: 'Sitio Azteca · 2 taxis libres por aquí' }));
    expect(todos[1].etiqueta).toBeUndefined();
    const libertad = marcasLibres(d, 'sitio-libertad');
    expect(libertad.length).toBe(1);
    expect(libertad[0]).toEqual(expect.objectContaining({ color: '#1971c2', detalle: 'Sitio Libertad · 1 taxi libre por aquí' }));
    expect(marcasLibres(null, '')).toEqual([]);
  });
});
