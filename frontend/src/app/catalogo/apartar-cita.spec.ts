import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { ClienteSesionService } from '../cuenta/cliente-sesion';
import { ApartarCita } from './apartar-cita';
import { CitaPendiente, apartaEnPagina } from './apartado-en-pagina';
import { CarritoService } from './carrito';
import { Negocio, Producto } from './catalogo.model';
import { CitaElegida } from './elegir-horario';

const negocio = { slug: 'estudio-melgarejo', nombre: 'Estudio Melgarejo', tipo: 'VENTA', modoPedido: 'CITA', agendaActiva: true, whatsapp: '5219510000000' } as Negocio;
const corte = { id: 1, nombre: 'Corte', precio: 120, unidadPrecio: null, imagenUrl: '', bloquesCita: 1, negocioSlug: negocio.slug } as Producto;
const peinado = { ...corte, id: 2, nombre: 'Peinado', precio: 250 } as Producto;
const cita: CitaElegida = { fecha: '2026-12-24', hora: '12:00', empleadoId: 3, texto: 'Jueves 24, 12:00 a 13:00 con Laura' };

describe('apartar cita en una pantalla', () => {
  let conSesion: boolean;
  let http: HttpTestingController;
  let ventana: { location: { href: string }; close: ReturnType<typeof vi.fn> };

  beforeEach(() => {
    localStorage.clear();
    conSesion = true;
    ventana = { location: { href: '' }, close: vi.fn() };
    vi.spyOn(window, 'open').mockReturnValue(ventana as unknown as Window);
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(), provideHttpClientTesting(), provideRouter([]),
        { provide: ClienteSesionService, useValue: { activa: () => conSesion, cliente: () => (conSesion ? { nombre: 'Ana', telefono: '9510000001' } : null) } },
      ],
    });
    TestBed.overrideComponent(ApartarCita, { set: { template: '', imports: [] } });
    http = TestBed.inject(HttpTestingController);
  });
  afterEach(() => vi.restoreAllMocks());

  function crear(): any {
    const f = TestBed.createComponent(ApartarCita);
    f.componentRef.setInput('negocio', negocio);
    f.componentRef.setInput('productos', [corte, peinado]);
    f.componentRef.setInput('catalogo', [corte, peinado]);
    f.detectChanges();
    return f.componentInstance;
  }

  it('solo se enciende en los negocios elegidos y con agenda prendida', () => {
    expect(apartaEnPagina(negocio)).toBe(true);
    expect(apartaEnPagina({ ...negocio, agendaActiva: false })).toBe(false);
    expect(apartaEnPagina({ ...negocio, slug: 'lash-studio' })).toBe(false);
    expect(apartaEnPagina(undefined)).toBe(false);
  });

  it('elige y quita servicios con el carrito de siempre', () => {
    const c = crear();
    c.alternar(corte);
    c.alternar(peinado);
    expect(c.total()).toContain('370');
    expect(c.bloques()).toBe(2);
    c.alternar(corte);
    expect(TestBed.inject(CarritoService).lineas(negocio.slug).map((l) => l.productoId)).toEqual([2]);
  });

  it('dice lo que falta y no envía nada', async () => {
    const c = crear();
    await c.apartar();
    expect(c.faltan()).toEqual(['elegir un servicio', 'elegir el horario']);
    http.expectNone(() => true);
  });

  it('manda el mismo pedido que la página de siempre y abre WhatsApp', async () => {
    const c = crear();
    c.alternar(corte);
    c.cita.set(cita);
    const fin = c.apartar();
    const r = http.expectOne((q) => q.url.endsWith('/pedidos/carrito'));
    expect(r.request.body).toMatchObject({
      negocio: negocio.slug, entrega: 'RECOGER', entregar: null, lineas: [{ productoId: 1, cantidad: 1 }],
      cita: { fecha: '2026-12-24', hora: '12:00', empleadoId: 3 },
    });
    r.flush({ folio: 'EST-1', cuando: cita.texto, pago: null });
    await fin;
    expect(c.listo()).toEqual({ folio: 'EST-1', cita: cita.texto });
    expect(ventana.location.href).toContain('EST-1');
    expect(TestBed.inject(CarritoService).lineas(negocio.slug)).toEqual([]);
  });

  it('con anticipo va a pagar y no abre WhatsApp', async () => {
    const ir = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const c = crear();
    c.alternar(corte);
    c.cita.set(cita);
    const fin = c.apartar();
    http.expectOne((q) => q.url.endsWith('/pedidos/carrito')).flush({ folio: 'EST-2', cuando: null, pago: 'tok' });
    await fin;
    expect(ir).toHaveBeenCalledWith(['/pago', 'tok']);
    expect(ventana.close).toHaveBeenCalled();
    expect(c.listo()).toBeNull();
  });

  it('si alguien más ganó el horario avisa y conserva los servicios', async () => {
    const c = crear();
    c.alternar(corte);
    c.cita.set(cita);
    const fin = c.apartar();
    http.expectOne((q) => q.url.endsWith('/pedidos/carrito')).flush({ mensaje: 'Ese horario se acaba de ocupar.' }, { status: 409, statusText: 'Conflict' });
    await fin;
    expect(c.error()).toContain('ocupar');
    expect(c.lineas().length).toBe(1);
  });

  it('quita de la cita lo que el negocio ya no ofrece y avisa', () => {
    TestBed.inject(CarritoService).agregar(negocio.slug, { ...corte, id: 99, nombre: 'Paquete retirado' }, 1, 'CITA');
    TestBed.inject(CarritoService).agregar(negocio.slug, { ...corte, precio: 100 }, 1, 'CITA');
    const c = crear();
    TestBed.tick();
    expect(c.quitados()).toEqual(['Paquete retirado']);
    expect(c.lineas().map((l: { productoId: number; precio: number }) => [l.productoId, l.precio])).toEqual([[1, 120]]);
  });

  it('un rechazo conserva el horario elegido y el aviso', async () => {
    const c = crear();
    c.alternar(corte);
    c.cita.set(cita);
    TestBed.tick();
    const fin = c.apartar();
    http.expectOne((q) => q.url.endsWith('/pedidos/carrito')).flush({ mensaje: 'Espera unos minutos.' }, { status: 429, statusText: 'x' });
    await fin;
    // Al volver a cargar los horarios la elección se escribe otra vez, igual.
    c.cita.set({ ...cita });
    TestBed.tick();
    expect(c.cita()).toEqual(cita);
    expect(c.error()).toContain('Espera');
  });

  it('sin sesión recuerda el horario y regresa a esta página', async () => {
    conSesion = false;
    const ir = vi.spyOn(TestBed.inject(Router), 'navigate').mockResolvedValue(true);
    const c = crear();
    c.alternar(corte);
    c.cita.set(cita);
    await c.apartar();
    expect(ir).toHaveBeenCalledWith(['/cuenta/entrar'], { queryParams: { volver: '/estudio-melgarejo', pedido: 1 } });
    expect(TestBed.inject(CitaPendiente).de(negocio.slug)).toEqual(cita);
    expect(crear().cita()).toEqual(cita);
  });
});
