import { minutos, segundos } from './editar-negocio';
import { esIdYoutube, miniaturaYoutube } from '../../catalogo/videos-youtube';

describe('fragmento del video de presentación', () => {
  it('lee minutos y segundos o solo segundos', () => {
    expect(segundos('0:21')).toBe(21);
    expect(segundos('1:05')).toBe(65);
    expect(segundos('31')).toBe(31);
    expect(segundos('  ')).toBeNull();
    expect(segundos('1:75')).toBeNaN();
    expect(segundos('abc')).toBeNaN();
  });

  it('muestra los segundos como m:ss', () => {
    expect(minutos(21)).toBe('0:21');
    expect(minutos(81)).toBe('1:21');
  });

  it('solo acepta ids de YouTube', () => {
    expect(esIdYoutube('aMSvIW2byac')).toBe(true);
    expect(esIdYoutube('JLoxk6vEe-0')).toBe(true);
    expect(esIdYoutube('javascript:x')).toBe(false);
    expect(esIdYoutube(null)).toBe(false);
    expect(miniaturaYoutube('aMSvIW2byac')).toBe('https://i.ytimg.com/vi/aMSvIW2byac/hqdefault.jpg');
  });
});
