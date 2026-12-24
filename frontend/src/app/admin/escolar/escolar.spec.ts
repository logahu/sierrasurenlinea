import { seccionesDe } from '../negocios/negocio-tabs';
import { enlaceWhatsApp, recordatorio } from './cobranza-page';
import { cicloSugerido } from './escuela-page';
import { textoRecibo } from './recibo-page';
import { Adeudo, Cargo, Recibo, gradosDe, hoyEnMexico, nombreNivel, periodoDe, pesos, resumenImportacion, saldoDe, telefonoLegible } from './escolar.model';

const adeudo: Adeudo = {
  alumnoId: 1, alumno: 'Juan Pérez', grupo: 'Primaria 3.º A', cargosVencidos: 1, saldoVencido: 1100, saldo: 3100,
  tutor: 'Rosa Pérez López', telefono: '9512223344',
};

describe('control escolar en el panel', () => {
  it('solo las escuelas tienen la sección Escuela en el menú del negocio', () => {
    const textos = (modulos: string[]) =>
      seccionesDe({ tipo: 'VENTA', modoPedido: 'COMPRA', modulos } as never).flatMap((g) => g.enlaces.map((e) => e.ruta.join('/')));
    expect(textos(['escolar'])).toEqual(expect.arrayContaining(['escolar', 'escolar/alumnos', 'escolar/cobranza']));
    expect(textos([]).some((r) => r.startsWith('escolar'))).toBe(false);
  });

  it('pesos, niveles, grados y periodos', () => {
    expect(pesos(1234.5)).toBe('$1,234.50');
    expect(pesos(null)).toBe('$0.00');
    expect(nombreNivel('PROFESIONAL_TECNICO')).toBe('Profesional técnico');
    expect(nombreNivel(null)).toBe('Todos los niveles');
    expect(gradosDe('SECUNDARIA')).toEqual([1, 2, 3]);
    expect(periodoDe('2026-12-13')).toBe('2026-12');
    expect(telefonoLegible('529511112233')).toBe('951 111 2233');
    expect(telefonoLegible('12')).toBe('12');
    expect(hoyEnMexico(new Date('2026-12-14T03:00:00Z'))).toBe('2026-12-13');
  });

  it('el ciclo sugerido va de agosto a julio', () => {
    expect(cicloSugerido('2026-12-13')).toEqual({ nombre: '2026-2027', inicio: '2026-08-24', fin: '2027-07-15' });
    expect(cicloSugerido('2027-03-01').nombre).toBe('2026-2027');
    expect(cicloSugerido('2027-06-10').nombre).toBe('2027-2028');
  });

  it('el resumen de la importación dice qué falta', () => {
    const base = { renglones: 3, nuevos: 3, omitidos: 0, inscritos: 2, conTutor: 2, errores: [], aplicado: false };
    expect(resumenImportacion(base)).toBe('Todo bien: 3 alumnos nuevos · 2 con grupo · 2 con tutor. Revisa y confirma para guardar.');
    expect(resumenImportacion({ ...base, aplicado: true, omitidos: 1 })).toBe('Listo: 3 alumnos nuevos · 2 con grupo · 2 con tutor · 1 ya estaba.');
    expect(resumenImportacion({ ...base, errores: [{ renglon: 3, mensaje: 'x' }] })).toMatch(/^1 renglón tiene errores.*o guarda solo los correctos/);
    expect(resumenImportacion({ ...base, nuevos: 0, errores: [{ renglon: 3, mensaje: 'x' }] })).not.toContain('correctos');
    expect(resumenImportacion({ ...base, aplicado: true, errores: [{ renglon: 3, mensaje: 'x' }] })).toMatch(/^Listo:.*Falta 1 renglón por corregir/);
  });

  it('el recibo se manda por WhatsApp con sus conceptos y dice si se canceló', () => {
    const r: Recibo = {
      escuela: 'Colegio Demo', rvoe: null, cct: null, direccion: null, telefonoEscuela: null, alumnoId: 7, alumno: 'Ana Pérez', grupo: null,
      tutor: 'María', telefono: '9511234567', cobro: 'Marta',
      pago: { id: 1, folio: 24, monto: 2950, forma: 'EFECTIVO', referencia: null, fecha: '2026-12-24', estado: 'APLICADO', motivoCancelacion: null,
        aplicado: [{ cargoId: 1, descripcion: 'Colegiatura diciembre', monto: 2600 }, { cargoId: 2, descripcion: 'Uniforme', monto: 350 }] },
    };
    expect(textoRecibo(r)).toBe('*Colegio Demo*\nRecibo de pago folio 24\nAlumno: Ana Pérez\n• Colegiatura diciembre: $2,600.00\n'
      + '• Uniforme: $350.00\nTotal: $2,950.00 (efectivo)\nFecha: 24/12/2026\nGracias por su pago.');
    const cancelado = textoRecibo({ ...r, pago: { ...r.pago, estado: 'CANCELADO' } });
    expect(cancelado).toContain('folio 24 (CANCELADO)');
    expect(cancelado).not.toContain('Gracias');
  });

  it('el monto sugerido suma los cargos marcados', () => {
    const c = (id: number, saldo: number) => ({ id, saldo }) as Cargo;
    expect(saldoDe([c(1, 2100), c(2, 350.1), c(3, 2000)], new Set([1, 2]))).toBe(2450.1);
    expect(saldoDe([c(1, 2100)], new Set())).toBe(0);
  });

  it('recordatorio por WhatsApp al tutor que paga', () => {
    const texto = recordatorio(adeudo, 'Colegio Juárez');
    expect(texto).toBe('Hola, Rosa. Le escribimos de Colegio Juárez: Juan Pérez tiene $1,100.00 vencidos. '
      + 'Si ya pagó, por favor ignore este mensaje. ¡Gracias!');
    expect(enlaceWhatsApp('951 222 3344', 'hola')).toBe('https://wa.me/529512223344?text=hola');
    expect(enlaceWhatsApp('529512223344', 'a b')).toBe('https://wa.me/529512223344?text=a%20b');
    expect(enlaceWhatsApp(null, 'x')).toBeNull();
  });
});
