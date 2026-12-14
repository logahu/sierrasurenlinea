import { DIAS_RETOQUE, textoRetoque } from './retoques-servicio';

describe('aviso de retoque', () => {
  it('dice cada cuánto se avisa', () => {
    expect(textoRetoque(null)).toBe('Sin aviso');
    expect(textoRetoque(15)).toBe('A los 15 días');
    expect(textoRetoque(30)).toBe('A los 30 días');
    expect(textoRetoque(90)).toBe('A los 3 meses');
  });

  it('solo ofrece días que acepta el servidor (7 a 365)', () => {
    expect(DIAS_RETOQUE.every((d) => d >= 7 && d <= 365)).toBe(true);
  });
});
