import { Temporada, enTemporada, temaDeServidor, temporadaActual, temporadaDe } from './temporada';

const fecha = (mes: number, dia: number, anio = 2026) => new Date(anio, mes - 1, dia, 12);

describe('temporadaDe (calendario real)', () => {
  it('Navidad va del 1 al 25 de diciembre', () => {
    expect(temporadaDe(fecha(11, 30))).toBeNull();
    expect(temporadaDe(fecha(12, 1))?.slug).toBe('navidad');
    expect(temporadaDe(fecha(12, 8))?.slug).toBe('navidad');
    expect(temporadaDe(fecha(12, 25))?.slug).toBe('navidad');
    expect(temporadaDe(fecha(12, 26))).toBeNull();
  });

  it('Reyes Magos va del 2 al 6 de enero', () => {
    expect(temporadaDe(fecha(1, 1, 2027))).toBeNull();
    expect(temporadaDe(fecha(1, 2, 2027))?.slug).toBe('reyes');
    expect(temporadaDe(fecha(1, 6, 2027))?.slug).toBe('reyes');
    expect(temporadaDe(fecha(1, 7, 2027))).toBeNull();
  });

  it('fuera de temporada no hay adornos', () => {
    expect(temporadaDe(fecha(3, 15))).toBeNull();
  });
});

describe('enTemporada con rango que cruza el año', () => {
  const reyes: Temporada = { slug: 'x', nombre: 'X', inicio: [12, 26], fin: [1, 6], saludo: '' };

  it('incluye ambos lados del año nuevo', () => {
    expect(enTemporada(reyes, fecha(12, 26))).toBe(true);
    expect(enTemporada(reyes, fecha(12, 31))).toBe(true);
    expect(enTemporada(reyes, fecha(1, 1, 2027))).toBe(true);
    expect(enTemporada(reyes, fecha(1, 6, 2027))).toBe(true);
  });

  it('excluye lo de fuera', () => {
    expect(enTemporada(reyes, fecha(12, 25))).toBe(false);
    expect(enTemporada(reyes, fecha(1, 7, 2027))).toBe(false);
  });
});

describe('temporadaDe con temporadas encimadas', () => {
  it('gana la primera de la lista', () => {
    const a: Temporada = { slug: 'a', nombre: 'A', inicio: [2, 1], fin: [2, 14], saludo: '' };
    const b: Temporada = { slug: 'b', nombre: 'B', inicio: [2, 10], fin: [2, 20], saludo: '' };
    expect(temporadaDe(fecha(2, 12), [a, b])?.slug).toBe('a');
    expect(temporadaDe(fecha(2, 18), [a, b])?.slug).toBe('b');
  });
});

describe('temporadaActual (vista previa)', () => {
  it('?temporada=navidad la muestra en cualquier fecha', () => {
    expect(temporadaActual(fecha(6, 1), 'navidad')?.slug).toBe('navidad');
  });

  it('?temporada=ninguna la apaga aun en diciembre', () => {
    expect(temporadaActual(fecha(12, 10), 'ninguna')).toBeNull();
  });

  it('un slug desconocido se ignora y manda la fecha', () => {
    expect(temporadaActual(fecha(12, 10), 'halloween')?.slug).toBe('navidad');
    expect(temporadaActual(fecha(6, 1), 'halloween')).toBeNull();
  });
});

describe('temaDeServidor', () => {
  it('usa el saludo del panel para una temporada que el sitio conoce', () => {
    const t = temaDeServidor({ modo: 'FIJO', temporada: { slug: 'reyes', nombre: 'Reyes', saludo: 'Hola' }, paleta: null });
    expect(t.temporada?.slug).toBe('reyes');
    expect(t.temporada?.saludo).toBe('Hola');
    expect(t.paleta).toBeNull();
  });

  it('ignora temporadas y paletas que esta versión no sabe pintar', () => {
    expect(temaDeServidor({ modo: 'FIJO', temporada: { slug: 'halloween', nombre: 'X', saludo: 'X' }, paleta: null }))
      .toEqual({ temporada: null, paleta: null });
    expect(temaDeServidor({ modo: 'PALETA', temporada: null, paleta: 'neon' })).toEqual({ temporada: null, paleta: null });
  });

  it('pasa la paleta elegida', () => {
    expect(temaDeServidor({ modo: 'PALETA', temporada: null, paleta: 'anil' })).toEqual({ temporada: null, paleta: 'anil' });
  });
});
