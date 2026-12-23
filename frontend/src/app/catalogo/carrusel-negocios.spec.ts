import { ordenCarrusel } from './carrusel-negocios';

describe('ordenCarrusel', () => {
  it('pone primero a los patrocinados y respeta el orden del resto', () => {
    const l = [
      { slug: 'a', patrocinado: false },
      { slug: 'b', patrocinado: true },
      { slug: 'c' },
      { slug: 'd', patrocinado: true },
    ];
    expect(ordenCarrusel(l).map((n) => n.slug)).toEqual(['b', 'd', 'a', 'c']);
  });

  it('no cambia la lista original', () => {
    const l = [{ slug: 'a' }, { slug: 'b', patrocinado: true }];
    ordenCarrusel(l);
    expect(l.map((n) => n.slug)).toEqual(['a', 'b']);
  });
});
