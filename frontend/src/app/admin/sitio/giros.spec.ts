import { direccionGiro, moverGiro } from './giros';

describe('giros', () => {
  it('arma la dirección como el backend', () => {
    expect(direccionGiro('Servicios educativos')).toBe('servicios-educativos');
    expect(direccionGiro('  Ópticas & Lentes ')).toBe('opticas-lentes');
  });

  it('mueve un giro un lugar sin salirse de la lista', () => {
    expect(moverGiro(['a', 'b', 'c'], 'b', -1)).toEqual(['b', 'a', 'c']);
    expect(moverGiro(['a', 'b', 'c'], 'b', 1)).toEqual(['a', 'c', 'b']);
    expect(moverGiro(['a', 'b', 'c'], 'a', -1)).toEqual(['a', 'b', 'c']);
    expect(moverGiro(['a', 'b', 'c'], 'c', 1)).toEqual(['a', 'b', 'c']);
  });
});
