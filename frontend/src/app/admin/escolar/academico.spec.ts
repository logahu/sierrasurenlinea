import { seccionesDe } from '../negocios/negocio-tabs';
import {
  CapturaCalificaciones, Falta, avisoDeFalta, calificacionTexto, leerCalificacion, promedioTruncado, reprobada, resumenLista,
} from './academico.model';
import { revisarCaptura } from './calificaciones-page';
import { cambiosDelCuadro } from './cuadro-calificaciones';

describe('lo académico en el panel', () => {
  it('el menú de la escuela trae asistencia, calificaciones y materias', () => {
    const rutas = seccionesDe({ tipo: 'VENTA', modoPedido: 'COMPRA', modulos: ['escolar'] } as never)
      .flatMap((g) => g.enlaces.map((e) => e.ruta.join('/')));
    expect(rutas).toEqual(expect.arrayContaining(['escolar/asistencia', 'escolar/calificaciones', 'escolar/materias']));
  });

  it('lee calificaciones de 5 a 10 con un decimal', () => {
    expect(leerCalificacion(' 8 ')).toBe(8);
    expect(leerCalificacion('9,5')).toBe(9.5);
    expect(leerCalificacion('')).toBeNull();
    expect(leerCalificacion('4.9')).toBeNaN();
    expect(leerCalificacion('8.25')).toBeNaN();
    expect(leerCalificacion('diez')).toBeNaN();
    expect(reprobada(5.9)).toBe(true);
    expect(reprobada(6)).toBe(false);
    expect(reprobada(null)).toBe(false);
    expect(calificacionTexto(8)).toBe('8.0');
    expect(calificacionTexto(null)).toBe('—');
  });

  it('revisa la captura antes de guardar', () => {
    const c = {
      numerica: true,
      alumnos: [{ alumnoId: 1, alumno: 'Pérez Ana', valor: 9, observacion: null }, { alumnoId: 2, alumno: 'Ruiz Carlos', valor: null, observacion: null }],
    } as CapturaCalificaciones;
    expect(revisarCaptura(c, { 2: { valor: '7.5', observacion: ' bien ' } })).toEqual({
      ok: true, calificaciones: [{ alumnoId: 1, valor: 9, observacion: null }, { alumnoId: 2, valor: 7.5, observacion: 'bien' }],
    });
    expect(revisarCaptura(c, { 2: { valor: '11', observacion: '' } })).toEqual({
      ok: false, error: 'La calificación de Ruiz Carlos debe ir de 5 a 10 con a lo más un decimal.',
    });
    const kinder = { ...c, numerica: false } as CapturaCalificaciones;
    expect(revisarCaptura(kinder, { 1: { valor: '9', observacion: 'Reconoce vocales' } })).toEqual({
      ok: true, calificaciones: [{ alumnoId: 1, valor: null, observacion: 'Reconoce vocales' }, { alumnoId: 2, valor: null, observacion: null }],
    });
  });

  it('del cuadro guarda solo lo que cambió, sin perder la observación', () => {
    const c = (materiaId: number, materia: string) => ({
      materiaId, materia, alumnos: [{ alumnoId: 1, alumno: 'Pérez Ana', valor: 9, observacion: 'Participa' }, { alumnoId: 2, alumno: 'Ruiz Carlos', valor: 7, observacion: null }],
    }) as CapturaCalificaciones;
    const cs = [c(10, 'Español'), c(11, 'Historia')];
    const r = cambiosDelCuadro(cs, { '10-1': '9.5', '10-2': '7.0', '11-2': '' });
    expect(r.ok && r.cambios.map((x) => [x.captura.materiaId, x.calificaciones])).toEqual([
      [10, [{ alumnoId: 1, valor: 9.5, observacion: 'Participa' }]],
      [11, [{ alumnoId: 2, valor: null, observacion: null }]],
    ]);
    expect(cambiosDelCuadro(cs, { '11-2': '4' })).toEqual({ ok: false, error: 'Historia de Ruiz Carlos: debe ir de 5 a 10 con a lo más un decimal.' });
  });

  it('trunca el promedio como la boleta', () => {
    expect(promedioTruncado([8.3, 8.3, 8.4])).toBe(8.3);
    expect(promedioTruncado([9.9, 10])).toBe(9.9);
    expect(promedioTruncado([null, 7])).toBe(7);
    expect(promedioTruncado([null])).toBeNull();
  });

  it('resume el pase de lista y avisa la falta', () => {
    expect(resumenLista([{ estado: 'PRESENTE' }, { estado: 'PRESENTE' }, { estado: 'FALTA' }, { estado: null }]))
      .toBe('2 presentes · 1 falta · 1 sin pasar');
    expect(resumenLista([])).toBe('Sin alumnos');
    const f: Falta = { alumnoId: 1, alumno: 'Lucía Martínez', grupo: 'Primaria 3.º A', estado: 'FALTA', nota: null, tutor: 'Rosa Martínez', telefono: '9512223344' };
    expect(avisoDeFalta(f, 'Colegio Juárez', '2026-12-10')).toBe(
      'Hola, Rosa. Le escribimos de Colegio Juárez: Lucía Martínez no asistió a clases el 2026-12-10. Si hubo algún motivo, por favor avísenos. ¡Gracias!');
    expect(avisoDeFalta({ ...f, estado: 'RETARDO', tutor: null }, 'X', 'hoy')).toMatch(/^Hola\. .*llegó tarde el hoy/);
  });
});
