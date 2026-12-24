import { menuDe } from '../menu-panel';
import { seccionesDe } from '../negocios/negocio-tabs';
import { textoAsignacion } from './personal.model';

const textos = (rol: 'MAESTRO' | 'CAJA') =>
  menuDe({ rol, negocioSlug: 'colegio', veAgenda: false, veTianguis: false }).map((g) => [g.titulo, g.opciones.map((o) => `${o.texto} ${o.ruta}`)]);

describe('personal de la escuela', () => {
  it('el maestro solo ve asistencia, calificaciones y circulares de su escuela', () => {
    expect(textos('MAESTRO')).toEqual([['Día a día', [
      'Asistencia /admin/escuela/colegio/asistencia', 'Calificaciones /admin/escuela/colegio/calificaciones',
      'Circulares /admin/escuela/colegio/circulares',
    ]]]);
  });

  it('caja solo ve caja, adeudos y pagos en línea', () => {
    expect(textos('CAJA')).toEqual([['Día a día', ['Caja /admin/escuela/colegio/caja', 'Adeudos /admin/escuela/colegio/adeudos',
      'Pagos en línea /admin/escuela/colegio/pagos-en-linea']]]);
  });

  it('el encargado administra el personal desde el menú de la escuela', () => {
    const rutas = seccionesDe({ tipo: 'VENTA', modoPedido: 'COMPRA', modulos: ['escolar'] } as never)
      .flatMap((g) => g.enlaces.map((e) => e.ruta.join('/')));
    expect(rutas).toContain('escolar/personal');
    expect(rutas).toContain('escolar/circulares');
  });

  it('describe cada asignación', () => {
    expect(textoAsignacion({ id: 1, grupoId: 2, grupo: 'Primaria 3.º A', materiaId: null, materia: 'Todas las materias' }))
      .toBe('Primaria 3.º A · titular');
    expect(textoAsignacion({ id: 1, grupoId: 2, grupo: 'Primaria 4.º A', materiaId: 7, materia: 'Matemáticas' }))
      .toBe('Primaria 4.º A · Matemáticas');
  });
});
