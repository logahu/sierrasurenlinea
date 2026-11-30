import { restante } from './pago.model';

describe('restante', () => {
  const ahora = Date.parse('2026-11-30T10:00:00Z');

  it('cuenta minutos y segundos del anticipo', () => {
    expect(restante('2026-11-30T10:19:42Z', ahora)).toBe('19:42 min');
  });

  it('en horas cuando falta mucho', () => {
    expect(restante('2026-12-02T12:30:00Z', ahora)).toBe('50 h 30 min');
  });

  it('nada si ya venció', () => {
    expect(restante('2026-11-30T09:59:59Z', ahora)).toBeNull();
  });
});
