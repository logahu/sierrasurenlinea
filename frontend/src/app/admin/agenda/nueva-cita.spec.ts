import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { CitaAgenda } from '../admin.model';
import { NuevaCita, ServicioCita, diezDigitos, masDias, porCategoria } from './nueva-cita';

const servicio = (id: number, categoria: string): ServicioCita => ({
  id, nombre: `Servicio ${id}`, categoria, precio: 100, unidadPrecio: null, minutos: 30,
});

describe('nueva cita', () => {
  it('agrupa por categoría, limpia el teléfono y suma días', () => {
    expect(porCategoria([servicio(1, 'A'), servicio(2, 'B'), servicio(3, 'A')]).map((g) => [g.nombre, g.servicios.length]))
      .toEqual([['A', 2], ['B', 1]]);
    expect(diezDigitos('951 123 45 67')).toBe('9511234567');
    expect(diezDigitos('+52 1 951 123 4567')).toBe('9511234567');
    expect(diezDigitos('5215512345')).toBe('5215512345');
    expect(diezDigitos('123')).toBeNull();
    expect(masDias('2026-12-23', 30)).toBe('2027-01-22');
  });

  it('pide las horas libres, exige los datos y manda la cita', async () => {
    TestBed.configureTestingModule({ providers: [provideHttpClient(), provideHttpClientTesting()] });
    const http = TestBed.inject(HttpTestingController);
    const f = TestBed.createComponent(NuevaCita);
    f.componentRef.setInput('slug', 'consultorio');
    f.componentRef.setInput('hoy', '2026-12-23');
    f.componentRef.setInput('dia', '2026-12-20'); // un día pasado: arranca en hoy
    let creada: CitaAgenda | undefined;
    f.componentInstance.creada.subscribe((c) => (creada = c));
    const el: HTMLElement = f.nativeElement;
    const listo = async () => { await f.whenStable(); f.detectChanges(); };

    f.detectChanges();
    http.expectOne((r) => r.url.endsWith('/admin/nueva-cita/consultorio/servicios')).flush([servicio(7, 'Limpieza')]);
    await listo();
    el.querySelector<HTMLInputElement>('.servicios input')!.click();
    f.detectChanges();
    TestBed.tick();
    const horas = http.expectOne((r) => r.url.endsWith('/horarios'));
    expect(horas.request.params.getAll('servicios')).toEqual(['7']);
    expect(horas.request.params.get('fecha')).toBe('2026-12-23');
    expect(horas.request.params.has('empleado')).toBe(false);
    horas.flush({ duracionMinutos: 30, abierto: true, aviso: null, horarios: [{ hora: '10:00', libres: [1] }] });
    await listo();

    const enviar = () => { el.querySelector('form')!.dispatchEvent(new Event('submit')); f.detectChanges(); };
    enviar();
    expect(el.querySelector('[role=alert]')!.textContent).toContain('Elige la hora');
    el.querySelector<HTMLButtonElement>('.horas button')!.click();
    const escribir = (sel: string, v: string) => {
      const i = el.querySelector<HTMLInputElement>(sel)!;
      i.value = v;
      i.dispatchEvent(new Event('input'));
    };
    escribir('input[maxlength="80"]', ' Rosa ');
    escribir('input[type=tel]', '951 123 4567');
    enviar();
    const post = http.expectOne((r) => r.method === 'POST');
    expect(post.request.body).toEqual({
      servicios: [7], fecha: '2026-12-23', hora: '10:00', empleadoId: null, nombre: 'Rosa', telefono: '9511234567', notas: null,
    });
    post.flush({ pedidoId: 5 });
    expect(creada?.pedidoId).toBe(5);
  });
});
