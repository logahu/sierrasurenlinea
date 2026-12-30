import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { DescargaApp } from './descarga-app';

describe('DescargaApp', () => {
  it('lleva a la descarga de la app y avisa que es de prueba', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const f = TestBed.createComponent(DescargaApp);
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;
    expect(el.querySelector('a')?.getAttribute('href')).toBe('/apps');
    expect(el.textContent).toContain('versión de prueba');
    expect(el.textContent).toContain('Todos los negocios');
  });

  it('acepta un texto propio de la página', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const f = TestBed.createComponent(DescargaApp);
    f.componentRef.setInput('texto', 'Aparta tu cita desde la app.');
    f.detectChanges();
    expect((f.nativeElement as HTMLElement).textContent).toContain('Aparta tu cita desde la app.');
  });
});
