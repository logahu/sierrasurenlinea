import { diasParaVencer, etiquetaUnidad } from './taxis-page';
import { menuDe } from '../menu-panel';

describe('panel del sitio de taxis', () => {
  it('etiqueta de la unidad y días para que venza la licencia', () => {
    expect(etiquetaUnidad({ numero: '7', placas: 'ABC-123-A', modelo: null })).toBe('Unidad 7 · ABC-123-A');
    expect(diasParaVencer('2026-12-31', '2026-12-01')).toBe(30);
    expect(diasParaVencer('2026-11-30', '2026-12-01')).toBe(-1);
    expect(diasParaVencer(null, '2026-12-01')).toBeNull();
  });

  it('la base ve su sitio y el chofer su turno; ninguno ve Pedidos', () => {
    const textos = (rol: 'BASE' | 'CHOFER') =>
      menuDe({ rol, negocioSlug: 'sitio-azteca', veAgenda: false, veTianguis: false, veSitioTaxi: rol === 'BASE' })
        .flatMap((g) => g.opciones.map((o) => o.texto + ' ' + o.ruta));
    expect(textos('BASE')).toContain('Mi sitio /admin/negocios/sitio-azteca/taxis');
    expect(textos('BASE').some((t) => t.startsWith('Pedidos'))).toBe(false);
    expect(textos('CHOFER')).toContain('Mi turno /admin/mi-turno');
    expect(textos('CHOFER').some((t) => t.startsWith('Pedidos'))).toBe(false);
  });
});
