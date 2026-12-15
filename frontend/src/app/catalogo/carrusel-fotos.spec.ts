import { TestBed } from '@angular/core/testing';
import { CarruselFotos, esFotoSegura } from './carrusel-fotos';

function montar(fotos: string[]) {
  const f = TestBed.createComponent(CarruselFotos);
  f.componentRef.setInput('fotos', fotos);
  f.componentRef.setInput('nombre', 'Lash Studio');
  f.detectChanges();
  return { f, el: f.nativeElement as HTMLElement };
}

describe('CarruselFotos', () => {
  it('solo acepta fotos https o del propio sitio', () => {
    expect(esFotoSegura('https://fotos.sierrasurenlinea.com.mx/lash/a.webp')).toBe(true);
    expect(esFotoSegura('/img/ejemplo.webp')).toBe(true);
    expect(esFotoSegura('img/ramo-rosas-rojas.svg')).toBe(true);
    expect(esFotoSegura('javascript:alert(1)')).toBe(false);
    expect(esFotoSegura('http://inseguro.com/a.jpg')).toBe(false);
  });

  it('sin fotos no muestra nada', () => {
    const { el } = montar([]);
    expect(el.querySelector('section')).toBeNull();
  });

  it('una sola foto, sin flechas ni puntos', () => {
    const { el } = montar(['/a.webp']);
    expect(el.querySelectorAll('img').length).toBe(1);
    expect(el.querySelector('.flechas')).toBeNull();
    expect(el.querySelector('.puntos')).toBeNull();
  });

  it('muestra las fotos válidas sin repetir, con un punto por foto, y los puntos llevan a cada foto', () => {
    const { f, el } = montar(['/a.webp', '/b.webp', 'javascript:x', '/a.webp', '/c.webp']);
    const imgs = el.querySelectorAll('img');
    expect(imgs.length).toBe(3);
    expect(imgs[1].getAttribute('alt')).toBe('Lash Studio, foto 2');
    const puntos = el.querySelectorAll<HTMLButtonElement>('.puntos button');
    expect(puntos.length).toBe(3);
    expect(puntos[0].getAttribute('aria-current')).toBe('true');

    const anterior = el.querySelector<HTMLButtonElement>('[aria-label="Foto anterior"]')!;
    expect(anterior.disabled).toBe(true);
    puntos[2].click();
    f.detectChanges();
    expect(puntos[2].getAttribute('aria-current')).toBe('true');
    expect(anterior.disabled).toBe(false);
    el.querySelector<HTMLButtonElement>('[aria-label="Foto anterior"]')!.click();
    f.detectChanges();
    expect(puntos[1].getAttribute('aria-current')).toBe('true');
  });
});
