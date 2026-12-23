import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { Type } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CatalogoPage } from './catalogo-page';
import { PedidoPage } from './pedido-page';
import { ProductoPage } from './producto-page';

/** Página de un negocio cuando la API responde con error (en cualquier orden). */
describe('páginas de un negocio que no se puede mostrar', () => {
  async function abrir(slug: string, pagina: Type<unknown> = CatalogoPage, id?: string) {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), provideRouter([])],
    });
    const f = TestBed.createComponent(pagina);
    f.componentRef.setInput('negocio', slug);
    if (id) f.componentRef.setInput('id', id);
    TestBed.tick();
    const http = TestBed.inject(HttpTestingController);
    const responde = async (ruta: string, status: number) => {
      http.expectOne((r) => r.url.endsWith(ruta)).flush(null, { status, statusText: 'x' });
      // Sin `whenStable`: la otra petición puede seguir pendiente, y la pantalla ya debe avisar.
      await new Promise((r) => setTimeout(r));
      TestBed.tick();
    };
    return { texto: () => (f.nativeElement as HTMLElement).textContent!.replace(/\s+/g, ' '), responde };
  }

  it('404: dice que no lo encontró, sin quedarse en «Cargando…»', async () => {
    const p = await abrir('consultorio-dental');
    await p.responde('/negocios/consultorio-dental', 404);
    expect(p.texto()).toContain('No encontramos ese negocio');
    expect(p.texto()).not.toContain('Cargando');
    await p.responde('/negocios/consultorio-dental/productos', 404);
    expect(p.texto()).toContain('No encontramos ese negocio');
  });

  it('404: tampoco parece falla de conexión si los productos contestan primero', async () => {
    const p = await abrir('consultorio-dental');
    await p.responde('/negocios/consultorio-dental/productos', 404);
    expect(p.texto()).toContain('No encontramos ese negocio');
    await p.responde('/negocios/consultorio-dental', 404);
    expect(p.texto()).toContain('No encontramos ese negocio');
  });

  it('falla del servidor: ofrece reintentar', async () => {
    const p = await abrir('estudio-melgarejo');
    await p.responde('/negocios/estudio-melgarejo', 504);
    expect(p.texto()).toContain('No pudimos cargar el catálogo');
    expect(p.texto()).toContain('Reintentar');
  });

  it('la página del pedido también avisa', async () => {
    const p = await abrir('consultorio-dental', PedidoPage);
    await p.responde('/negocios/consultorio-dental', 404);
    expect(p.texto()).toContain('No encontramos ese negocio');
  });

  it('la página de un producto también avisa', async () => {
    const p = await abrir('consultorio-dental', ProductoPage, '1084');
    await p.responde('/productos/1084', 404);
    expect(p.texto()).not.toContain('Cargando');
    expect(p.texto()).toMatch(/No encontramos|no está disponible|No pudimos/);
  });
});
