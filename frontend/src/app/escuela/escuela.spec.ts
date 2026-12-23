import { codigoLegible, periodosCortos, porcentajeAsistencia, sinLeer, totalElegido } from './escuela.model';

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

  it('acorta los periodos solo si no se confunden', () => {
    expect(periodosCortos(['1er trimestre', '2.º trimestre'])).toEqual(['1er', '2.º']);
    expect(periodosCortos(['Parcial 1', 'Parcial 2'])).toEqual(['Parcial 1', 'Parcial 2']);
  });

  it('suma solo los cargos elegidos', () => {
    const cargos = [{ id: 1, saldo: 2500 }, { id: 2, saldo: 350.5 }, { id: 3, saldo: 0.1 }];
    expect(totalElegido(cargos, new Set([1, 2]))).toBe(2850.5);
    expect(totalElegido(cargos, new Set([3, 2]))).toBe(350.6);
    expect(totalElegido(cargos, new Set())).toBe(0);
  });
});
