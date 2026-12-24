import { enlaceQr, modulosQr, trazoQr } from './codigo-qr';

describe('Códigos QR', () => {
  it('pasan por /qr/ para contarse y llevan el origen', () => {
    expect(enlaceQr('estudio-melgarejo', 'resena')).toBe('https://sierrasurenlinea.com.mx/qr/estudio-melgarejo/resena?de=qr');
  });

  it('forman una cuadrícula cuadrada con las tres esquinas y margen de 4', () => {
    const m = modulosQr(enlaceQr('sitio-azteca', 'agendar'));
    const n = m.length;
    expect(m.every((f) => f.length === n)).toBe(true);
    for (const [f, c] of [[0, 0], [0, n - 7], [n - 7, 0]]) {
      expect(m[f].slice(c, c + 7)).toEqual(Array(7).fill(true));
    }
    const t = trazoQr(m);
    expect(t.lado).toBe(n + 8);
    expect(t.trazo.startsWith('M4 4h1v1h-1z')).toBe(true);
  });
});
