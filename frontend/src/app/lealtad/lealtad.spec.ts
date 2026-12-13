import { casillas, textoMovimiento } from './lealtad.model';
import { resumenPrograma } from './aviso-lealtad';
import { ejemploRegla } from '../admin/lealtad/lealtad-page';

describe('programa de lealtad', () => {
  const saldo = (sellos: number, meta = 10) => ({
    puntos: 0, sellos, sellosMeta: meta, gratisDisponibles: Math.floor(sellos / meta), sellosParaElSiguiente: meta - (sellos % meta),
  });

  it('llena las casillas de la tarjeta de sellos', () => {
    expect(casillas(saldo(3)).filter(Boolean).length).toBe(3);
    expect(casillas(saldo(3)).length).toBe(10);
    // Con el gratis ganado la tarjeta se ve completa hasta que se usa.
    expect(casillas(saldo(10)).every(Boolean)).toBe(true);
    expect(casillas(saldo(12)).every(Boolean)).toBe(true);
  });

  it('explica cada movimiento', () => {
    const base = { puntos: 0, sellos: 0, estado: 'APLICADO' as const, recompensa: null, detalle: null };
    expect(textoMovimiento({ ...base, tipo: 'PUNTOS', puntos: 23 })).toBe('+23 puntos');
    expect(textoMovimiento({ ...base, tipo: 'SELLO', sellos: 1 })).toBe('+1 sello');
    expect(textoMovimiento({ ...base, tipo: 'CANJE', puntos: -40, estado: 'PENDIENTE', recompensa: 'Taza' }))
      .toBe('Taza (-40 puntos) · por entregar');
    expect(textoMovimiento({ ...base, tipo: 'AJUSTE', puntos: 4, sellos: -1 })).toBe('Ajuste: +4 puntos, -1 sellos');
  });

  it('resume el programa y da un ejemplo de la regla', () => {
    const premios = [{ id: 1, nombre: 'Taza', descripcion: null, puntos: 50, fotoUrl: null, agotado: false }];
    expect(resumenPrograma({ sellosActivo: true, sellosMeta: 10, puntosActivo: true, pesosPorPunto: 10, premios }))
      .toBe('Cada 10 servicios, el siguiente es gratis · 1 punto por cada $10 para premios como taza');
    expect(ejemploRegla({ sellosActivo: true, sellosMeta: 10, puntosActivo: true, pesosPorPunto: 10 }))
      .toBe('Un servicio de $230 entregado le da 23 puntos y 1 sello. Con 10 sellos, el siguiente servicio es gratis.');
    expect(ejemploRegla({ sellosActivo: false, sellosMeta: 10, puntosActivo: false, pesosPorPunto: 10 })).toBe('');
  });
});
