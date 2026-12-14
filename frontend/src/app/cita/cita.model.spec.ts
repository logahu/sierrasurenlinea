import { primerNombre, titulo } from './cita.model';

describe('cita.model', () => {
  it('el título dice si la cita está por confirmar, confirmada o ya no está activa', () => {
    expect(titulo({ situacion: 'ACTIVA', respuesta: null })).toBe('¿Nos vemos en tu cita?');
    expect(titulo({ situacion: 'ACTIVA', respuesta: 'CONFIRMADA' })).toBe('Tu cita está confirmada');
    expect(titulo({ situacion: 'ACTIVA', respuesta: 'CAMBIO' })).toBe('Tu cita está confirmada');
    expect(titulo({ situacion: 'CANCELADA', respuesta: 'CANCELADA' })).toBe('Tu cita está cancelada');
    expect(titulo({ situacion: 'PASADA', respuesta: null })).toBe('Esta cita ya pasó');
  });

  it('saluda solo con el primer nombre', () => {
    expect(primerNombre('Lucía Pérez')).toBe('Lucía');
    expect(primerNombre(null)).toBe('');
  });
});
