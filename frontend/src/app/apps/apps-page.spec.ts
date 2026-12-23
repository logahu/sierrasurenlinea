import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { AppsPage } from './apps-page';

describe('AppsPage', () => {
  it('ofrece las dos apps desde el release de prueba y avisa que es versión de prueba', () => {
    TestBed.configureTestingModule({ providers: [provideRouter([])] });
    const f = TestBed.createComponent(AppsPage);
    f.detectChanges();
    const el = f.nativeElement as HTMLElement;

    const enlaces = Array.from(el.querySelectorAll<HTMLAnchorElement>('a.descargar')).map((a) => a.getAttribute('href'));
    expect(enlaces).toEqual([
      'https://github.com/logahu/sierrasurenlinea/releases/download/apps-prueba/sierrasur-clientes.apk',
      'https://github.com/logahu/sierrasurenlinea/releases/download/apps-prueba/sierrasur-chofer.apk',
    ]);
    expect(el.querySelector('.prueba')?.textContent).toContain('Versión de prueba');
    expect(el.textContent).toContain('iPhone');
  });
});
