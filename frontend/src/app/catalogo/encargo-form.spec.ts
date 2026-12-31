import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideServiceWorker } from '@angular/service-worker';
import { vi } from 'vitest';
import { ClienteSesionService } from '../cuenta/cliente-sesion';
import { EncargoForm } from './encargo-form';

const negocio = { slug: 'encarguitos', nombre: 'Encarguitos', tipo: 'SERVICIO', whatsapp: '5219510000000', tiposEncargo: [], topeAdelanto: 500 };
const centro = { id: 34, nombre: 'Centro', precio: 30, unidadPrecio: 'por mandado', caracteristicas: [], imagenUrl: '' };
const cliente = { nombre: 'Ana', telefono: '9511234567', direccion: 'Juárez 10', lat: null, lng: null };

describe('EncargoForm', () => {
  let f: ComponentFixture<EncargoForm>;
  let http: HttpTestingController;
  const el = () => f.nativeElement as HTMLElement;
  const abrir = vi.fn();

  async function pintar() {
    await new Promise((ok) => setTimeout(ok));
    f.detectChanges();
  }
  async function enviar(veces = 1) {
    for (let i = 0; i < veces; i++) el().querySelector('form')!.dispatchEvent(new Event('submit'));
    await pintar();
  }

  beforeEach(async () => {
    sessionStorage.setItem('ssl:borrador-encargo', JSON.stringify({
      datos: { tipo: 'super', detalle: 'tortillas', zona: '34' }, lugarId: null, colonia: { nombre: 'Centro', zona: 'Centro' },
    }));
    vi.stubGlobal('open', abrir);
    abrir.mockClear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]), provideHttpClient(), provideHttpClientTesting(), provideServiceWorker('x.js', { enabled: false }),
        { provide: ClienteSesionService, useValue: { cliente: signal(cliente), activa: () => true, token: () => 'x' } },
      ],
    });
    f = TestBed.createComponent(EncargoForm);
    f.componentRef.setInput('negocio', negocio);
    f.componentRef.setInput('tarifas', [centro]);
    http = TestBed.inject(HttpTestingController);
    f.detectChanges();
    await pintar();
    await pintar();
  });
  afterEach(() => vi.unstubAllGlobals());

  const pedidos = () => http.match((r) => r.method === 'POST' && r.url.endsWith('/pedidos'));

  it('muestra el costo antes de pedir', () => {
    expect(el().querySelector('.resumen .total')!.textContent).toContain('$30');
  });

  it('sin colonia no pide la zona, que aún no se ve', async () => {
    (f.componentInstance as unknown as { col: { seleccion: { set(v: null): void } } }).col.seleccion.set(null);
    await enviar();
    expect(pedidos()).toHaveLength(0);
    expect(el().querySelector('.resumen .faltan')!.textContent).toContain('tu colonia');
    expect(el().querySelector('.resumen .faltan')!.textContent).not.toContain('la zona');
  });

  it('registra una sola vez, da el folio y no abre WhatsApp', async () => {
    await enviar(2);
    const p = pedidos();
    expect(p).toHaveLength(1);
    expect(p[0].request.body).toMatchObject({ negocio: 'encarguitos', cuando: 'Lo antes posible', zona: 'Centro' });
    p[0].flush({ id: 7, folio: 'ENC-00007' });
    await pintar();
    expect(el().textContent).toContain('ENC-00007');
    expect(abrir).not.toHaveBeenCalled();
    expect(el().querySelector<HTMLAnchorElement>('.listo a.wa')!.href).toContain('ENC-00007');
  });

  it('al volver muestra lo que sigue en curso, sin quitar el formulario', async () => {
    http.expectOne((r) => r.url.endsWith('/clientes/encargos')).flush([
      { id: 5, folio: 'ENC-00005', tipo: 'Pagos y trámites', modo: 'MANDADO', estado: 'EN_CAMINO', entregar: 'Juárez 10', repartidor: null },
    ]);
    await pintar();
    expect(el().querySelector('.en-curso')!.textContent).toContain('ENC-00005');
    expect(el().querySelector('form')).not.toBeNull();
  });

  it('si el servidor lo rechaza muestra por qué y conserva lo escrito', async () => {
    await enviar();
    pedidos()[0].flush({ mensaje: 'Ese negocio no recibe pedidos en línea.' }, { status: 400, statusText: 'x' });
    await pintar();
    expect(el().textContent).toContain('Ese negocio no recibe pedidos en línea.');
    expect(el().querySelector('a.wa')).toBeNull();
    expect(el().querySelector('textarea')!.value).toBe('tortillas');
  });

  it('sin respuesta no lo da por enviado y ofrece WhatsApp', async () => {
    await enviar();
    pedidos()[0].error(new ProgressEvent('error'));
    await pintar();
    expect(el().querySelector('.listo')).toBeNull();
    expect(el().textContent).toContain('No pudimos confirmar');
    expect(el().querySelector('a.wa')).not.toBeNull();
  });
});
