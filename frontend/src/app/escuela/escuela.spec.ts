import { codigoLegible, porcentajeAsistencia, sinLeer } from './escuela.model';

describe('portal de padres', () => {
  it('acomoda el código como lo da la escuela', () => {
    expect(codigoLegible('abcd 2345')).toBe('ABCD-2345');
    expect(codigoLegible(' ABCD-2345 ')).toBe('ABCD-2345');
    expect(codigoLegible('abc')).toBe('abc');
  });

  it('cuenta los avisos sin leer', () => {
    expect(sinLeer(0)).toBeNull();
    expect(sinLeer(1)).toBe('1 aviso sin leer');
    expect(sinLeer(3)).toBe('3 avisos sin leer');
  });

  it('saca el porcentaje de asistencia sin castigar las justificadas', () => {
    expect(porcentajeAsistencia({ asistencias: 0, faltas: 0, retardos: 0, justificadas: 0 })).toBeNull();
    expect(porcentajeAsistencia({ asistencias: 17, faltas: 2, retardos: 1, justificadas: 0 })).toBe(90);
    expect(porcentajeAsistencia({ asistencias: 18, faltas: 0, retardos: 0, justificadas: 2 })).toBe(100);
  });
});
