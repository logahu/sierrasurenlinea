import { TestBed } from '@angular/core/testing';
import { of } from 'rxjs';
import { Dialogo } from '../../compartido/dialogo';
import { MisViajes, TaxisApi } from './taxis.api';
import { ViajesChofer, textoLugar } from './viajes-chofer';

const viaje = (id: number, destino: string) => ({
  id, folio: 'ROL-' + id, estado: 'SOLICITADO', origen: 'Centro', destino, pasajeros: 2, estimado: 50, mensajes: [],
  pasajero: { nombre: 'Paty', telefono: '9510000000' }, creado: new Date().toISOString(),
}) as never;

function datos(extra: Partial<MisViajes>): MisViajes {
  return { enCurso: null, disponibles: [], puedeTomar: true, programados: [],
    rol: { activo: true, segundos: 30, lugar: 1, total: 3, ofrecido: null, restan: null }, ...extra };
}

async function pantalla(d: MisViajes, api: Partial<Record<keyof TaxisApi, unknown>> = {}) {
  TestBed.configureTestingModule({
    providers: [{ provide: TaxisApi, useValue: { misViajes: () => of(d), ...api } }, { provide: Dialogo, useValue: {} }],
  });
  const f = TestBed.createComponent(ViajesChofer);
  await f.whenStable();
  return f;
}
const texto = (f: { nativeElement: HTMLElement }) => f.nativeElement.textContent!.replace(/\s+/g, ' ');

describe('rol de turnos en el celular del chofer', () => {
  it('dice cuántos van antes', () => {
    expect(textoLugar(1)).toBe('Te toca el siguiente viaje.');
    expect(textoLugar(2)).toBe('Falta 1 antes que tú.');
    expect(textoLugar(5)).toBe('Faltan 4 antes que tú.');
  });

  it('sin viaje que contestar muestra su lugar', async () => {
    const t = texto(await pantalla(datos({ rol: { activo: true, segundos: 30, lugar: 2, total: 3, ofrecido: null, restan: null } })));
    expect(t).toContain('Tu lugar en el rol');
    expect(t).toContain('2 de 3');
    expect(t).not.toContain('Aceptar viaje');
  });

  it('cuando le toca, cuenta los segundos y puede rechazarlo', async () => {
    const rechazar = vi.fn(() => of(datos({ rol: { activo: true, segundos: 30, lugar: 3, total: 3, ofrecido: null, restan: null } })));
    const f = await pantalla(datos({ disponibles: [viaje(7, 'San José')],
      rol: { activo: true, segundos: 30, lugar: 1, total: 3, ofrecido: 7, restan: 20 } }), { rechazar });
    expect(texto(f)).toContain('Centro → San José');
    expect(f.nativeElement.querySelector('.cuenta').textContent).toMatch(/^(19|20) s$/);
    [...f.nativeElement.querySelectorAll('button')].find((b: HTMLButtonElement) => b.textContent === 'Rechazar')!.click();
    await f.whenStable();
    expect(rechazar).toHaveBeenCalledWith(7);
    expect(texto(f)).toContain('3 de 3');
  });

  it('los viajes que nadie tomó se pueden tomar; sin rol sigue la lista de siempre', async () => {
    const abierto = texto(await pantalla(datos({ disponibles: [viaje(8, 'Guixé')] })));
    expect(abierto).toContain('Viajes abiertos');
    TestBed.resetTestingModule();
    const sinRol = texto(await pantalla(datos({ disponibles: [viaje(8, 'Guixé')], rol: undefined })));
    expect(sinRol).toContain('Viajes por tomar');
    expect(sinRol).not.toContain('Tu lugar en el rol');
  });
});
