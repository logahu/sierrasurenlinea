import { TestBed } from '@angular/core/testing';
import { Dialogo } from './dialogo';
import { DialogoSitio } from './dialogo-sitio';

describe('Dialogo', () => {
  it('responde cada pregunta en orden, una a la vez', async () => {
    const d = TestBed.inject(Dialogo);
    const primera = d.confirmar('¿Primera?');
    const segunda = d.pedirTexto('¿Segunda?');

    expect(d.actual()?.mensaje).toBe('¿Primera?');
    d.responder(true);
    expect(await primera).toBe(true);

    await Promise.resolve(); // el siguiente entra en otra vuelta
    expect(d.actual()?.mensaje).toBe('¿Segunda?');
    d.responder('  porque sí  ');
    expect(await segunda).toBe('porque sí');
    expect(d.actual()).toBeNull();
  });

  it('cancelar confirma false y pedirTexto null', async () => {
    const d = TestBed.inject(Dialogo);
    const c = d.confirmar('¿Seguro?');
    d.responder(false);
    expect(await c).toBe(false);
    await Promise.resolve();
    const t = d.pedirTexto('¿Motivo?');
    d.responder(null);
    expect(await t).toBeNull();
  });

  it('el componente muestra título, mensaje y botón de peligro, y aceptar responde true', async () => {
    const f = TestBed.createComponent(DialogoSitio);
    const d = TestBed.inject(Dialogo);
    const el = f.nativeElement as HTMLElement;
    const r = d.confirmar('Juan quedará con falta hoy.', { titulo: 'Marcar falta', aceptar: 'Marcar falta', peligro: true });
    f.detectChanges();

    expect(el.querySelector('h2')?.textContent).toContain('Marcar falta');
    expect(el.querySelector('.mensaje')?.textContent).toContain('Juan quedará con falta hoy.');
    expect(el.querySelector('dialog')?.classList.contains('peligro')).toBe(true);
    const botones = Array.from(el.querySelectorAll('button')).map((b) => b.textContent?.trim());
    expect(botones).toEqual(['Cancelar', 'Marcar falta']);

    (el.querySelector('form') as HTMLFormElement).dispatchEvent(new Event('submit', { cancelable: true }));
    expect(await r).toBe(true);
  });

  it('un texto obligatorio no deja aceptar vacío y la contraseña lleva el ojo', () => {
    const f = TestBed.createComponent(DialogoSitio);
    const d = TestBed.inject(Dialogo);
    const el = f.nativeElement as HTMLElement;
    void d.pedirTexto('Compártesela por un medio privado.', { contrasena: true, obligatorio: true });
    f.detectChanges();

    expect(el.querySelector('input[type="password"]')).not.toBeNull();
    expect(el.querySelector('.ojo-contrasena')).not.toBeNull();
    expect((el.querySelector('button[type="submit"]') as HTMLButtonElement).disabled).toBe(true);
  });
});
