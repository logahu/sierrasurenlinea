import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { estadoParaCliente } from '../cuenta/cuenta.model';
import { MisViajes } from './mis-viajes';
import { PaginaViajes, ViajePasado, ViajesApi, textoCancelacion } from './viaje';

const viaje = (id: number, extra: Partial<ViajePasado> = {}): ViajePasado => ({
  id, folio: `T-${id}`, sitio: 'Sitio Azteca', estado: 'TERMINADO', fecha: '2026-12-20T18:00:00Z',
  origen: 'Centro', origenReferencia: null, origenLat: null, origenLng: null,
  destino: `Colonia ${id}`, destinoReferencia: null, destinoLat: null, destinoLng: null,
  pasajeros: 1, costo: 50, aproximado: false, chofer: { id: 1, nombre: 'Beto', telefono: null, avatar: null } as unknown as ViajePasado['chofer'],
  taxi: { numero: '7', placas: 'ABC-1', modelo: null, color: null }, canceladoPor: null, motivoCancelacion: null,
  calificacion: null, puedeCalificar: false, ...extra,
});

function montar(paginas: ViajePasado[][], total: number) {
  const pasados = vi.fn((_: string, pagina: number) => of<PaginaViajes>({ viajes: paginas[pagina] ?? [], total, pagina, porPagina: 10 }));
  TestBed.configureTestingModule({ providers: [{ provide: ViajesApi, useValue: { pasados } }] });
  const f = TestBed.createComponent(MisViajes);
  f.componentRef.setInput('slug', 'sitio-azteca');
  f.componentRef.setInput('sitio', 'Sitio Azteca');
  const el = f.nativeElement as HTMLElement;
  const boton = (texto: string) => [...el.querySelectorAll('button')].find((b) => b.textContent?.includes(texto)) as HTMLButtonElement;
  return { f, el, boton, pasados };
}

describe('Mis viajes', () => {
  it('muestra la ruta, junta las páginas y repite el viaje elegido', async () => {
    const { f, el, boton } = montar([[viaje(1, { calificacion: 4 })], [viaje(2, { estado: 'CANCELADO', costo: null, canceladoPor: 'CHOFER', motivoCancelacion: 'No salió' })]], 2);
    await f.whenStable();
    expect(el.textContent).toContain('Centro → Colonia 1');
    expect(el.textContent).toContain('$50');
    boton('Ver más (1)').click();
    await f.whenStable();
    expect(el.querySelectorAll('.viaje')).toHaveLength(2);
    expect(boton('Ver más')).toBeUndefined();
    const elegido = vi.fn();
    f.componentInstance.repetir.subscribe(elegido);
    boton('Colonia 2').click();
    await f.whenStable();
    expect(el.textContent).toContain('Lo canceló el chofer: No salió');
    expect(el.textContent).toContain('Unidad 7 · ABC-1');
    boton('Pedir otra vez').click();
    expect(elegido.mock.calls[0][0].id).toBe(2);
  });

  it('sin viajes lo dice, y al calificar desde otra tarjeta se actualiza', async () => {
    const vacio = montar([[]], 0);
    await vacio.f.whenStable();
    expect(vacio.el.textContent).toContain('Aquí verás tus viajes con Sitio Azteca');
    TestBed.resetTestingModule();
    const { f, el } = montar([[viaje(1, { puedeCalificar: true })]], 1);
    await f.whenStable();
    expect(el.textContent).toContain('Sin calificar');
    f.componentInstance.marcar(1, 5);
    await f.whenStable();
    expect(el.textContent).not.toContain('Sin calificar');
    expect(el.textContent).toContain('★ 5');
  });

  it('los textos hablan de viajes, no de entregas', () => {
    expect(textoCancelacion({ canceladoPor: 'PASAJERO', motivoCancelacion: null })).toBe('Lo cancelaste tú');
    expect(estadoParaCliente({ modo: 'TAXI', estado: 'ACEPTADO', entrega: 'DOMICILIO' })).toBe('Taxi asignado');
    expect(estadoParaCliente({ modo: 'TAXI', estado: 'ENTREGADO', entrega: 'DOMICILIO' })).toBe('Terminado');
    expect(estadoParaCliente({ modo: 'COMIDA', estado: 'ENTREGADO', entrega: 'DOMICILIO' })).toBe('Entregado');
  });
});
