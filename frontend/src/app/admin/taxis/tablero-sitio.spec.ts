import { barras, diaCorto, horasVisibles, parte } from './tablero-sitio';

describe('tablero del sitio', () => {
  it('barras relativas al mayor y partes del total', () => {
    expect(barras([{ clave: '07', viajes: 2 }, { clave: '08', viajes: 4 }, { clave: '09', viajes: 0 }]).map((b) => b.alto)).toEqual([50, 100, 0]);
    expect(barras([{ clave: '07', viajes: 0 }]).map((b) => b.alto)).toEqual([0]);
    expect(parte(3, 12)).toBe('3 de 12 (25 %)');
    expect(parte(0, 0)).toBe('0');
  });

  it('las horas se recortan de 6 a 22, salvo que haya viajes fuera de ese horario', () => {
    const h = Array.from({ length: 24 }, (_, i) => ({ clave: String(i).padStart(2, '0'), viajes: 0 }));
    expect(horasVisibles(h).map((c) => c.clave)).toEqual(h.slice(6, 23).map((c) => c.clave));
    h[2].viajes = 1;
    h[23].viajes = 3;
    const v = horasVisibles(h);
    expect(v[0].clave).toBe('02');
    expect(v[v.length - 1].clave).toBe('23');
    expect(diaCorto('2026-12-28')).toBe('28 dic');
  });
});
