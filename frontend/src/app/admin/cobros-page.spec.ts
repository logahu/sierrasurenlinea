import { mensajeCobro } from './cobros-page';

describe('mensajeCobro', () => {
  it('saluda por el primer nombre e incluye monto y enlace', () => {
    const m = mensajeCobro(
      { clienteNombre: 'María Pérez', concepto: 'Ortodoncia', monto: 6000, enlace: 'https://sierrasurenlinea.com.mx/pago/abc' },
      'Consultorio Dental',
    );
    expect(m).toBe('Hola, María. Te comparto el enlace para pagar Ortodoncia ($6,000) a Consultorio Dental: https://sierrasurenlinea.com.mx/pago/abc');
  });
});
