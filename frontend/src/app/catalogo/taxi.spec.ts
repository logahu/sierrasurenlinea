import { esTaxi, mensajeTaxi } from './taxi';
import { tipoDe } from './directorio';
import { seccionesDe } from '../admin/negocios/negocio-tabs';
import { textosCatalogo } from '../admin/catalogo/textos';

describe('sitios de taxis', () => {
  it('lo decide el módulo de taxis, no el giro', () => {
    expect(esTaxi({ modulos: ['taxis'] })).toBe(true);
    expect(esTaxi({ modulos: ['agenda', 'whatsapp'] })).toBe(false);
    expect(esTaxi({ modulos: [] })).toBe(false);
    expect(esTaxi(undefined)).toBe(false);
  });

  it('arma el mensaje de WhatsApp para pedir el taxi', () => {
    expect(mensajeTaxi('Sitio Azteca', 'Universitaria', 'Centro', 'Portón verde', 'Ahora')).toBe(
      'Hola Sitio Azteca, quiero un taxi.\n*Recogerme en:* Universitaria\n*Referencia:* Portón verde\n*Voy a:* Centro\n*Cuándo:* Ahora',
    );
  });

  it('en el panel no muestra lista del mandado ni comida, y sus tarifas son por viaje', () => {
    const enlaces = seccionesDe({ tipo: 'SERVICIO', modoPedido: null, modulos: ['taxis'] }).flatMap((g) => g.enlaces.map((e) => e.texto));
    expect(enlaces).not.toContain('Lista del mandado');
    expect(enlaces).not.toContain('Comida');
    expect(enlaces).toContain('Contacto y base');
    expect(textosCatalogo('SERVICIO', true).unidades).toContain('por viaje');
    expect(tipoDe({ tipo: 'SERVICIO', modoPedido: null, giro: { slug: 'transporte', nombre: 'Transporte' }, modulos: ['taxis'] })).toBe('Taxis');
    expect(tipoDe({ tipo: 'SERVICIO', modoPedido: null, giro: { slug: 'transporte', nombre: 'Transporte' } })).toBe('Servicio');
  });
});
