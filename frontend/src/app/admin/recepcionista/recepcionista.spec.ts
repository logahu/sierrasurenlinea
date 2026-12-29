import { ConfiguracionRecepcionista } from '../admin.model';
import { seccionesDe } from '../negocios/secciones';
import { EJEMPLOS, MAX_REGLAS, conEjemplo, pendientes, puntosExplicados } from './recepcionista.model';

const c: ConfiguracionRecepcionista = {
  prendida: false, phoneNumberId: null, trato: 'TU', reglas: null,
  puntos: [
    { clave: 'SERVICIOS', listo: true, obligatorio: true },
    { clave: 'DIRECCION', listo: false, obligatorio: false },
    { clave: 'SERVIDOR_IA', listo: false, obligatorio: true },
    { clave: 'NUMERO', listo: false, obligatorio: true },
  ],
};

describe('recepcionista de WhatsApp', () => {
  it('solo cuenta como pendiente lo obligatorio', () => {
    expect(pendientes(c)).toBe(2);
  });

  it('el encargado no ve lo que solo resuelve el administrador', () => {
    expect(puntosExplicados(c, true).map((p) => p.clave)).toEqual(['SERVICIOS', 'DIRECCION', 'SERVIDOR_IA', 'NUMERO']);
    expect(puntosExplicados(c, false).map((p) => p.clave)).toEqual(['SERVICIOS', 'DIRECCION']);
  });

  it('un ejemplo se agrega sin borrar lo escrito y nunca pasa del límite', () => {
    expect(conEjemplo('  ', 'B')).toBe('B');
    expect(conEjemplo('- A\n', '- B')).toBe('- A\n- B');
    expect(conEjemplo('- A\n- B', '- B')).toBe('- A\n- B');
    expect(conEjemplo('a'.repeat(MAX_REGLAS), 'B')).toBeNull();
    for (const e of EJEMPLOS) expect(e.reglas.length).toBeLessThan(MAX_REGLAS / 2);
  });

  it('aparece en el menú solo de los negocios de citas', () => {
    const tiene = (modoPedido: string) => seccionesDe({ tipo: 'VENTA', modoPedido }).some((g) => g.enlaces.some((e) => e.seccion === 'recepcionista'));
    expect(tiene('CITA')).toBe(true);
    expect(tiene('COMPRA')).toBe(false);
  });
});
