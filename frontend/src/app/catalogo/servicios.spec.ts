import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { Producto } from './catalogo.model';
import { ElegirServicios } from './elegir-servicios';
import { agrupar, buscar, conFotoPropia, tieneDetalles } from './servicios';

let id = 0;
const s = (nombre: string, categoriaSlug: string, precio = 100, mas: Partial<Producto> = {}): Producto => ({
  id: ++id, nombre, descripcion: null, precio, unidadPrecio: null, caracteristicas: ['Duración: 1 hora'], imagenUrl: 'logo.png',
  negocioSlug: 'salon', negocioNombre: 'Salón', categoriaSlug, categoriaNombre: categoriaSlug === 'manicure' ? 'Manícure' : 'Dama', destacado: false, ...mas,
});
const categorias = [{ slug: 'unas', nombre: 'Uñas' }, { slug: 'manicure', nombre: 'Manícure' }, { slug: 'dama', nombre: 'Dama' }];
const dama = Array.from({ length: 9 }, (_, i) => s(`Corte ${i + 1}`, 'dama', 90 + i));
const gel = s('Gel tono liso', 'manicure', 150);
const todos = [...dama, gel];

describe('Servicios de un negocio con muchos', () => {
  it('agrupa en el orden del negocio, sin categorías vacías y con su precio más bajo', () => {
    expect(agrupar(todos, categorias).map((g) => [g.nombre, g.servicios.length, g.desde])).toEqual([['Manícure', 1, 150], ['Dama', 9, 90]]);
    expect(agrupar([s('Otro', 'nueva')], []).length).toBe(1);
  });

  it('busca sin acentos en el nombre y la categoría', () => {
    expect(buscar(todos, ' MANICURE gel ')).toEqual([gel]);
    expect(buscar(todos, 'pestañas')).toEqual([]);
  });

  it('la imagen repetida es de relleno; los detalles salen solo si agregan algo', () => {
    const propia = s('Mechas', 'dama', 850, { imagenUrl: 'mechas.jpg' });
    expect([...conFotoPropia([...todos, propia])]).toEqual([propia.id]);
    expect(tieneDetalles(gel, false)).toBe(false);
    expect(tieneDetalles({ ...gel, caracteristicas: ['Incluye: lavado'] }, false)).toBe(true);
  });

  function crear(categoria?: string) {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const f = TestBed.createComponent(ElegirServicios);
    const poner = (k: string, v: unknown) => f.componentRef.setInput(k, v);
    poner('slug', 'salon'); poner('servicios', todos); poner('categorias', categorias); poner('elegidos', new Set([dama[8].id])); poner('categoria', categoria);
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;
    const clic = (sel: string, i = 0) => { el.querySelectorAll<HTMLElement>(sel)[i].click(); f.detectChanges(); };
    return { f, el, clic, nombres: () => [...el.querySelectorAll('.servicio strong')].map((x) => x.textContent) };
  }

  it('abre una categoría a la vez y las largas se completan con «Ver más»', () => {
    const { el, clic, nombres } = crear();
    expect(nombres()).toEqual(['Gel tono liso']);
    clic('.cabeza', 1);
    expect(nombres().length).toBe(6);
    expect(el.querySelectorAll('.cabeza')[1].textContent).toContain('1 elegido');
    clic('.ver-mas');
    expect(nombres().length).toBe(9);
    expect(el.querySelector('.ver-mas')).toBeNull();
    clic('.cabeza', 1);
    expect(nombres()).toEqual([]);
  });

  it('abre la categoría de la dirección y avisa qué servicio se tocó', () => {
    const { f, clic, nombres } = crear('dama');
    expect(nombres()[0]).toBe('Corte 1');
    const tocado = vi.fn();
    f.componentInstance.alternar.subscribe(tocado);
    clic('.servicio');
    expect(tocado).toHaveBeenCalledWith(dama[0]);
  });
});
