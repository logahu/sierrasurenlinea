import { paraBuscar } from './productos-page';
import { renglones, textosCatalogo } from './textos';

describe('catálogo en el panel', () => {
  it('busca sin importar acentos ni mayúsculas', () => {
    expect(paraBuscar('  Ramo de CEMPASÚCHIL ')).toBe('ramo de cempasuchil');
    expect(paraBuscar('Niño')).toContain('nino');
  });

  it('las características van una por renglón', () => {
    expect(renglones('Medidas: 4 × 4 m\n\n  Capacidad: 8 niños  \n')).toEqual(['Medidas: 4 × 4 m', 'Capacidad: 8 niños']);
  });

  it('descarta los renglones de la plantilla que no se llenaron', () => {
    expect(renglones('Año: 2015\nKilometraje:  km\nColor:\nMotor: 1.6 L')).toEqual(['Año: 2015', 'Motor: 1.6 L']);
  });

  it('en Encarguitos el catálogo se llama tarifas', () => {
    expect(textosCatalogo('SERVICIO').plural).toBe('Tarifas');
    expect(textosCatalogo('SERVICIO').unidades).toContain('por mandado');
    expect(textosCatalogo('RENTA').unidades).toContain('por día');
    expect(textosCatalogo('VENTA').unidades).toEqual([]);
    expect(textosCatalogo('VENTA', false, false, true).plural).toBe('Servicios');
    expect(textosCatalogo('VENTA', false, false, true).unidades).toContain('por mes');
  });

  it('en tapicería (cotización) el catálogo se llama trabajos y el precio 0 se cotiza', () => {
    const t = textosCatalogo('VENTA', false, true);
    expect(t.plural).toBe('Trabajos');
    expect(t.ayudaUnidad).toContain('Precio a cotizar');
  });
});
