import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Dialogo } from '../compartido/dialogo';
import { Encargo, avanceDe, textoEncargo } from './encargo-seguimiento';
import { MiEncargo } from './mi-encargo';

const base: Encargo = {
  id: 7, folio: 'ENC-00007', tipo: 'Súper o mercado', modo: 'MANDADO', estado: 'NUEVO', entregar: 'Juárez 10', colonia: 'Centro',
  cuando: 'Lo antes posible', totalEstimado: null, creado: '', actualizado: '', prueba: false, repartidor: null, puedeCancelar: true,
};
const luis = { nombre: 'Luis', avatar: null, telefono: '9511112222' };

describe('seguimiento del encargo', () => {
  let f: ComponentFixture<MiEncargo>;
  let http: HttpTestingController;
  const el = () => f.nativeElement as HTMLElement;
  const crear = (e: Encargo) => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: Dialogo, useValue: { confirmar: async () => true } }],
    });
    f = TestBed.createComponent(MiEncargo);
    f.componentRef.setInput('id', e.id);
    f.componentRef.setInput('negocio', { nombre: 'Encarguitos', whatsapp: '5219510000000' });
    f.componentRef.setInput('inicial', e);
    http = TestBed.inject(HttpTestingController);
    f.detectChanges();
  };

  it('dice en qué va y quién lo lleva', () => {
    expect(textoEncargo(base)).toBe('Buscando quién lleve tu encargo');
    expect(textoEncargo({ ...base, estado: 'ACEPTADO' })).toContain('asignando repartidor');
    expect(textoEncargo({ ...base, estado: 'EN_CAMINO', repartidor: luis })).toBe('Luis va en camino');
    expect(textoEncargo({ ...base, estado: 'EN_CAMINO', modo: 'VIAJE' })).toBe('Tu conductor va por ti');
    expect(avanceDe('CANCELADO')).toBe(-1);
  });

  it('con repartidor deja llamarle y ya no cancelar', () => {
    crear({ ...base, estado: 'ACEPTADO', repartidor: luis, puedeCancelar: false });
    expect(el().querySelector<HTMLAnchorElement>('.llamar')!.href).toBe('tel:9511112222');
    expect(el().querySelector('.peligro')).toBeNull();
    expect(el().querySelectorAll('.hecho')).toHaveLength(2);
  });

  it('si lo aceptaron mientras cancelaba, lo explica y muestra en qué quedó', async () => {
    crear(base);
    el().querySelector<HTMLButtonElement>('.peligro')!.click();
    await new Promise((ok) => setTimeout(ok));
    http.expectOne((r) => r.method === 'POST' && r.url.endsWith('/clientes/encargos/7/cancelar'))
      .flush({ mensaje: 'Ya aceptaron tu encargo.' }, { status: 409, statusText: 'x' });
    http.expectOne((r) => r.method === 'GET').flush({ ...base, estado: 'ACEPTADO', repartidor: luis, puedeCancelar: false });
    f.detectChanges();
    expect(el().textContent).toContain('Ya aceptaron tu encargo.');
    expect(el().textContent).toContain('Luis se encarga de tu pedido');
    expect(el().querySelector('.peligro')).toBeNull();
  });
});
