import { Negocio } from './catalogo.model';
import { modoDe, textosDe } from './carrito';
import { esCotizacion, mensajeCotizacion, mensajeNegocio, precioCotizacion } from './contacto';
import { tipoDe } from './directorio';
import { guiaDe } from '../ayuda/ayuda';

const tapiceria = {
  slug: 'super-tapiceria',
  nombre: 'Super Tapicería',
  tipo: 'VENTA',
  modoPedido: 'COTIZA',
  colorPrimario: '#0a7482',
  soloMayoresEdad: false,
  agendaActiva: false,
} as Pick<Negocio, 'slug' | 'nombre' | 'tipo' | 'modoPedido' | 'colorPrimario' | 'soloMayoresEdad' | 'agendaActiva'>;

describe('negocios de cotización (tapicería)', () => {
  it('no tienen carrito', () => {
    expect(esCotizacion(tapiceria)).toBe(true);
    expect(modoDe(tapiceria)).toBeNull();
    expect(textosDe(tapiceria)).toBeNull();
    expect(esCotizacion({ modoPedido: 'COMPRA' })).toBe(false);
    expect(modoDe({ tipo: 'VENTA', modoPedido: null })).toBe('COMPRA');
  });

  it('el precio 0 se cotiza y uno mayor es «desde»', () => {
    expect(precioCotizacion({ precio: 0, unidadPrecio: null })).toBe('Precio a cotizar');
    expect(precioCotizacion({ precio: 450, unidadPrecio: null })).toBe('Desde $450');
  });

  it('el mensaje de WhatsApp pide cotización y recuerda mandar fotos', () => {
    const general = mensajeCotizacion(tapiceria);
    expect(general).toContain('cotizar un trabajo de tapicería');
    expect(general).toContain('fotos');
    expect(mensajeCotizacion(tapiceria, { nombre: 'Forro de volante' })).toContain('«Forro de volante»');
    // El botón general de «Datos del negocio» también pide cotización.
    expect(mensajeNegocio(tapiceria)).toBe(general);
    expect(mensajeNegocio({ nombre: 'TuRamoHoy' })).toContain('quiero más información');
  });

  it('el directorio y la guía lo explican como cotización', () => {
    expect(tipoDe(tapiceria)).toBe('Cotización');
    const guia = guiaDe(tapiceria);
    expect(guia.pasos.map((p) => p.titulo)).toContain('Manda fotos');
    expect(guia.consejos.length).toBeGreaterThan(1);
  });
});
