import { Tablero } from '../admin.model';
import { comparaVisitantes, conteoIncompleto, conversion, nombreOrigen, topeEje, variacion } from './tablero-page';

describe('tablero', () => {
  it('calcula el cambio contra el periodo anterior', () => {
    expect(variacion(125, 100)).toEqual({ texto: '+25 %', sube: true });
    expect(variacion(90, 100)).toEqual({ texto: '−10 %', sube: false });
    expect(variacion(5, 0)).toEqual({ texto: 'nuevo', sube: true });
    expect(variacion(0, 0)).toEqual({ texto: '', sube: null });
  });

  it('redondea el tope del eje', () => {
    expect(topeEje(0)).toBe(4);
    expect(topeEje(7)).toBe(10);
    expect(topeEje(23)).toBe(25);
    expect(topeEje(130)).toBe(200);
  });

  const periodo = (mas: Partial<Tablero>) =>
    ({ dias: 7, desde: '2027-01-01', pedidos: 5, visitas: 200, visitantes: 50, ...mas }) as Tablero;

  it('usa visitantes para el porcentaje solo si cubren todo el periodo', () => {
    expect(conversion(periodo({ visitantesDesde: '2027-01-01' }))?.valor).toBe(10);
    expect(conversion(periodo({ visitantesDesde: '2027-01-04' }))?.valor).toBe(2.5);
    expect(conversion(periodo({ visitantes: undefined }))?.valor).toBe(2.5);
    expect(conversion(periodo({ visitantes: 0, visitas: 0 }))).toBeNull();
    expect(conteoIncompleto(periodo({ visitantesDesde: '2027-01-04' }))).toBe('2027-01-04');
    expect(conteoIncompleto(periodo({ visitantesDesde: '2027-01-01' }))).toBeNull();
  });

  it('compara con el periodo anterior solo si también se contó completo', () => {
    expect(comparaVisitantes(periodo({ visitantesDesde: '2026-12-25' }))).toBe(true);
    expect(comparaVisitantes(periodo({ visitantesDesde: '2026-12-26' }))).toBe(false);
    expect(comparaVisitantes(periodo({}))).toBe(false);
  });

  it('nombra los orígenes', () => {
    expect(nombreOrigen('whatsapp')).toBe('WhatsApp');
    expect(nombreOrigen('nuevo')).toBe('nuevo');
  });
});
