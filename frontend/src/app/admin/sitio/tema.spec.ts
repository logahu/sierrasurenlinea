import { diasDelMes, hoyTexto, rangoTexto } from './tema';

describe('tema del sitio (panel)', () => {
  it('escribe el rango corto', () => {
    expect(rangoTexto({ inicioMes: 12, inicioDia: 1, finMes: 12, finDia: 25 })).toBe('1 dic – 25 dic');
    expect(rangoTexto({ inicioMes: 12, inicioDia: 26, finMes: 1, finDia: 6 })).toBe('26 dic – 6 ene');
  });

  it('febrero admite el 29', () => {
    expect(diasDelMes(2)).toBe(29);
    expect(diasDelMes(4)).toBe(30);
  });

  it('dice qué se ve hoy', () => {
    expect(hoyTexto({ modo: 'AUTOMATICO', temporada: { slug: 'reyes', nombre: 'Reyes Magos', saludo: '' }, paleta: null }))
      .toContain('«Reyes Magos»');
    expect(hoyTexto({ modo: 'AUTOMATICO', temporada: null, paleta: null })).toContain('no hay temporada');
    expect(hoyTexto({ modo: 'PALETA', temporada: null, paleta: 'anil' })).toContain('paleta');
  });
});
