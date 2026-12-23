import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AppsTaxi } from './apps-taxi';

describe('AppsTaxi', () => {
  it('lleva a la descarga de las apps y avisa que son de prueba', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const f = TestBed.createComponent(AppsTaxi);
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;
    expect(el.querySelector('a')?.getAttribute('href')).toBe('/apps');
    expect(el.textContent).toContain('versión de prueba');
    expect(el.textContent).toContain('app del chofer');
  });
});
