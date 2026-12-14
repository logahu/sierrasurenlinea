import { carriles, cuadriculaDelMes, inicioDeMes, moverVista, rangoDeVista, tituloDeMes, tituloDeRango } from './vistas-agenda';

describe('vistas de la agenda', () => {
  it('el mes se ve en semanas completas de lunes a domingo', () => {
    // Diciembre 2026 empieza en martes: desde el lunes 30 de noviembre, 5 semanas.
    expect(cuadriculaDelMes('2026-12-15')).toEqual({ desde: '2026-11-30', dias: 35 });
    // Agosto 2026 empieza en sábado y tiene 31 días: 6 semanas.
    expect(cuadriculaDelMes('2026-08-20')).toEqual({ desde: '2026-07-27', dias: 42 });
    // Febrero 2027 empieza en lunes y tiene 28 días: 4 semanas.
    expect(cuadriculaDelMes('2027-02-10')).toEqual({ desde: '2027-02-01', dias: 28 });
    expect(inicioDeMes('2026-12-15')).toBe('2026-12-01');
  });

  it('cada vista pide sus días y se mueve a su paso', () => {
    expect(rangoDeVista('dia', '2026-12-15')).toEqual({ desde: '2026-12-15', dias: 1 });
    expect(rangoDeVista('tres', '2026-12-15')).toEqual({ desde: '2026-12-15', dias: 3 });
    expect(rangoDeVista('semana', '2026-12-15')).toEqual({ desde: '2026-12-15', dias: 7 });
    expect(moverVista('dia', '2026-12-31', 1)).toBe('2027-01-01');
    expect(moverVista('tres', '2026-12-15', -1)).toBe('2026-12-12');
    expect(moverVista('semana', '2026-12-15', 1)).toBe('2026-12-22');
    expect(moverVista('mes', '2026-12-15', 1)).toBe('2027-01-01');
    expect(moverVista('mes', '2026-03-31', -1)).toBe('2026-02-01');
  });

  it('títulos en español', () => {
    expect(tituloDeRango('2026-12-15', 3)).toBe('15 – 17 de diciembre');
    expect(tituloDeRango('2026-12-30', 3)).toBe('30 de diciembre – 1 de enero');
    expect(tituloDeMes('2026-12-15')).toBe('Diciembre 2026');
  });

  it('las citas encimadas se reparten en carriles', () => {
    const c = (pedidoId: number, de: string, a: string) => ({ pedidoId, inicio: `2026-12-15T${de}:00`, fin: `2026-12-15T${a}:00` });
    const r = carriles([c(1, '10:00', '12:00'), c(2, '11:00', '12:30'), c(3, '12:00', '13:00'), c(4, '14:00', '15:00')]);
    expect(r.get(1)).toEqual({ carril: 0, de: 2 });
    expect(r.get(2)).toEqual({ carril: 1, de: 2 });
    expect(r.get(3)).toEqual({ carril: 0, de: 2 }); // reusa el carril que dejó libre la 1
    expect(r.get(4)).toEqual({ carril: 0, de: 1 }); // sola, todo el ancho
  });
});
