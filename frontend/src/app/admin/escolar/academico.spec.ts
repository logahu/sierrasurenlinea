import { seccionesDe } from '../negocios/negocio-tabs';
import {
  CapturaCalificaciones, Falta, avisoDeFalta, calificacionTexto, leerCalificacion, reprobada, resumenLista,
} from './academico.model';
import { revisarCaptura } from './calificaciones-page';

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
