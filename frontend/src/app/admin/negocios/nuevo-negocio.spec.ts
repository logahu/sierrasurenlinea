import { direccionDe, direccionValida, moduloDelGiro } from './nuevo-negocio';

describe('Dirección de un negocio nuevo', () => {
  it('se arma con el nombre, sin acentos ni signos', () => {
    expect(direccionDe('Consultorio Dental «Sonrisa»')).toBe('consultorio-dental-sonrisa');
    expect(direccionDe('  Fonda Doña Mary! ')).toBe('fonda-dona-mary');
    expect(direccionDe('¡¡ !!')).toBe('');
    expect(direccionDe('a'.repeat(80)).length).toBe(60);
  });

  it('la escrita a mano usa minúsculas, números y guiones', () => {
    expect(direccionValida('sitio-libertad')).toBe(true);
    expect(direccionValida('taller2')).toBe(true);
    expect(direccionValida('Con Espacios')).toBe(false);
    expect(direccionValida('-guion')).toBe(false);
    expect(direccionValida('ab')).toBe(false);
  });
});

describe('Giro de un negocio nuevo', () => {
  it('servicios educativos trae el control escolar', () => {
    expect(moduloDelGiro('educacion')).toBe('escolar');
    expect(moduloDelGiro('belleza')).toBeNull();
  });
});
