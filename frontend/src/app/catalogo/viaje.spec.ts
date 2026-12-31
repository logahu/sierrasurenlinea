import { Disponibles, activo, cuandoTexto, describirUnidad, enlacesNavegacion, faltaInvitado, horaLocal, marcasLibres, minutosDesde, notaRecargo, pasoDe, problemaHora, programadoIso, recargoA } from './viaje';

describe('viajes en taxi', () => {
  it('recargo nocturno, también cruzando la medianoche', () => {
    const n = { monto: 10, inicio: '22:00', fin: '06:00' };
    expect(['21:59', '22:00', '23:30', '00:00', '05:59', '06:00'].map((h) => recargoA(n, h))).toEqual([0, 10, 10, 10, 10, 0]);
    const madrugada = { monto: 15, inicio: '01:00', fin: '05:00' };
    expect(['00:59', '01:00', '04:59', '05:00', '23:00'].map((h) => recargoA(madrugada, h))).toEqual([0, 15, 15, 0, 0]);
    expect(recargoA({ ...n, monto: 0 }, '23:00')).toBe(0);
    expect(recargoA(null, '23:00')).toBe(0);
    expect(horaLocal(Date.parse('2026-12-24T06:05:00Z'))).toBe('00:05');
    expect(notaRecargo({ estimado: 60, recargo: 10 })).toBe('incluye $10 de recargo nocturno');
    expect(notaRecargo({ estimado: null, recargo: 10 })).toBe('más $10 de recargo nocturno');
    expect(notaRecargo({ estimado: 50, recargo: 0 })).toBe('');
  });

  it('lo que necesita quien pide sin cuenta', () => {
    expect(faltaInvitado(' ', '9511234567', true)).toContain('nombre');
    expect(faltaInvitado('Inés', '951 123', true)).toContain('10 dígitos');
    expect(faltaInvitado('Inés', '951 123 4567', false)).toContain('acepta');
    expect(faltaInvitado('Inés', '+52 951 123 4567', true)).toBeNull();
  });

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
