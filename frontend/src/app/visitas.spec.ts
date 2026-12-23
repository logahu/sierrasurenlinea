import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { VisitasService, folio, rutaDeUrl } from './visitas';
import { SesionService } from './admin/sesion';
import { cambiarNoContar } from './visitantes';
import { environment } from '../environments/environment';

describe('visitas', () => {
  beforeEach(() => {
    sessionStorage.clear();
    localStorage.clear();
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
  });

  it('normaliza la ruta de la página', () => {
    expect(rutaDeUrl('/')).toBe('/');
    expect(rutaDeUrl('')).toBe('/');
    expect(rutaDeUrl('/turamohoy?categoria=ramos')).toBe('/turamohoy');
    expect(rutaDeUrl('/Inflables/producto/23/')).toBe('/inflables/producto/23');
    expect(rutaDeUrl('/vinateria#contacto')).toBe('/vinateria');
  });

  it('muestra el total como folio', () => {
    expect(folio(184)).toBe('SSL-000184');
    expect(folio(1234567)).toBe('SSL-1234567');
  });

  it('cuenta la página una sola vez por sesión', () => {
    const api = TestBed.inject(VisitasService);
    const http = TestBed.inject(HttpTestingController);
    const totales: (number | null)[] = [];

    api.registrar('/turamohoy').subscribe((t) => totales.push(t));
    const primera = http.expectOne(`${environment.apiUrl}/visitas`);
    expect(primera.request.body).toEqual({
      ruta: '/turamohoy',
      contar: true,
      visitantes: [
        { ambito: '/', diasDesde: 90, origen: 'directo' },
        { ambito: 'turamohoy', diasDesde: 90, origen: 'directo' },
      ],
    });
    primera.flush({ ruta: '/turamohoy', total: 7 });

    api.registrar('/turamohoy').subscribe((t) => totales.push(t));
    const segunda = http.expectOne(`${environment.apiUrl}/visitas`);
    expect(segunda.request.body).toEqual({ ruta: '/turamohoy', contar: false });
    segunda.flush({ ruta: '/turamohoy', total: 7 });

    expect(totales).toEqual([7, 7]);
    http.verify();
  });

  it('si el servidor falla no rompe nada y devuelve null', () => {
    const api = TestBed.inject(VisitasService);
    const http = TestBed.inject(HttpTestingController);
    let total: number | null | undefined;
    api.registrar('/').subscribe((t) => (total = t));
    http.expectOne(`${environment.apiUrl}/visitas`).flush('error', { status: 500, statusText: 'Error' });
    expect(total).toBeNull();
    // Como falló, no queda marcada: la próxima vez se vuelve a intentar contar.
    api.registrar('/').subscribe();
    const otra = http.expectOne(`${environment.apiUrl}/visitas`).request.body;
    expect(otra.contar).toBe(true);
    expect(otra.visitantes).toEqual([{ ambito: '/', diasDesde: 90, origen: 'directo' }]);
  });

  it('al pasar a otro negocio, el origen es el mismo sitio', () => {
    const api = TestBed.inject(VisitasService);
    const http = TestBed.inject(HttpTestingController);
    api.registrar('/turamohoy').subscribe();
    http.expectOne(`${environment.apiUrl}/visitas`).flush({ total: 1 });
    api.registrar('/belleza').subscribe();
    expect(http.expectOne(`${environment.apiUrl}/visitas`).request.body.visitantes)
      .toEqual([{ ambito: 'belleza', diasDesde: 90, origen: 'ssl' }]);
  });

  it('cambiar de página antes de la respuesta no cuenta dos veces al visitante', () => {
    const api = TestBed.inject(VisitasService);
    const http = TestBed.inject(HttpTestingController);
    api.registrar('/turamohoy').subscribe().unsubscribe();
    api.registrar('/turamohoy/producto/5').subscribe();
    const peticiones = http.match((p) => p.body.ruta === '/turamohoy/producto/5');
    expect(peticiones.length).toBe(1);
    expect(peticiones[0].request.body.visitantes).toBeUndefined();
  });

  it('con la sesión del panel abierta o si pidió no contar, solo consulta el total', () => {
    localStorage.setItem('ssl:sesion', JSON.stringify({
      token: 't', expira: new Date(Date.now() + 60_000).toISOString(), usuario: { rol: 'DUENO' },
    }));
    const http = TestBed.inject(HttpTestingController);
    TestBed.inject(VisitasService).registrar('/turamohoy').subscribe();
    expect(http.expectOne(`${environment.apiUrl}/visitas`).request.body).toEqual({ ruta: '/turamohoy', contar: false });

    TestBed.inject(SesionService).salir();
    cambiarNoContar(true);
    TestBed.inject(VisitasService).registrar('/turamohoy').subscribe();
    expect(http.expectOne(`${environment.apiUrl}/visitas`).request.body).toEqual({ ruta: '/turamohoy', contar: false });
  });
});
