import { signal } from '@angular/core';
import { Paginacion, botonesDePagina } from './paginacion';

describe('Paginacion', () => {
  const numeros = (n: number) => Array.from({ length: n }, (_, i) => i + 1);

  it('muestra 10 por página y el rango de cada una', () => {
    const lista = signal(numeros(23));
    const p = new Paginacion(() => lista());
    expect(p.paginas()).toBe(3);
    expect(p.visibles()).toEqual(numeros(10));
    expect([p.desde(), p.hasta()]).toEqual([1, 10]);
    p.ir(2);
    expect(p.visibles()).toEqual([21, 22, 23]);
    expect([p.desde(), p.hasta()]).toEqual([21, 23]);
  });

  it('no sale de las páginas que existen', () => {
    const p = new Paginacion(() => numeros(15));
    p.ir(9);
    expect(p.pagina()).toBe(1);
    p.ir(-3);
    expect(p.pagina()).toBe(0);
  });

  it('se acomoda si la lista se achica o crece', () => {
    const lista = signal(numeros(11));
    const p = new Paginacion(() => lista());
    p.ir(1);
    lista.set(numeros(10));
    expect(p.pagina()).toBe(0);
    p.irALaUltima();
    lista.set(numeros(31));
    expect(p.pagina()).toBe(3);
    expect(p.visibles()).toEqual([31]);
  });

  it('con la lista vacía no muestra rango', () => {
    const p = new Paginacion<number>(() => []);
    expect([p.total(), p.paginas(), p.desde(), p.hasta()]).toEqual([0, 1, 0, 0]);
  });

  it('resume los botones cuando hay muchas páginas', () => {
    expect(botonesDePagina(1, 3)).toEqual([1, 2, 3]);
    expect(botonesDePagina(6, 12)).toEqual([1, null, 5, 6, 7, null, 12]);
    expect(botonesDePagina(1, 12)).toEqual([1, 2, null, 12]);
    expect(botonesDePagina(12, 12)).toEqual([1, null, 11, 12]);
  });
});
