import { menuLateral } from './menu-lateral';
import { menuDe } from './menu-panel';
import { acentoDelPanel, negocioDeRuta } from './negocio-en-menu';
import { seccionDeRuta, seccionesDe } from './negocios/secciones';

const salon = { slug: 'estudio-melgarejo', tipo: 'VENTA' as const, modoPedido: 'CITA' as const, modulos: ['agenda' as const], agendaActiva: true };
const activas = (g: ReturnType<typeof menuLateral>) => g.flatMap((x) => x.opciones).filter((o) => o.activa).map((o) => o.texto);

describe('menú lateral único', () => {
  const encargado = menuDe({ rol: 'ENCARGADO', negocioSlug: salon.slug, veAgenda: true, veTianguis: false });
  const dueno = menuDe({ rol: 'DUENO', veAgenda: true, veTianguis: false });

  it('el encargado ve las secciones de su negocio en lugar de «Mi negocio»', () => {
    const m = menuLateral(encargado, salon, '/admin/agenda', false);
    expect(m.map((g) => g.titulo)).toEqual([
      'Día a día', 'Negocio', 'Lo que ofrece', 'Cómo atiende', 'Cobros en línea', 'Clientes', 'Datos del negocio', 'Personas y números',
    ]);
    expect(m[2].opciones.map((o) => o.texto)).toEqual(['Servicios', 'Categorías', 'Fotos']);
    expect(activas(m)).toEqual(['Agenda']);
  });

  it('el administrador conserva «Mis negocios» y el encargado y la actividad del negocio', () => {
    const m = menuLateral(dueno, salon, '/admin/negocios/estudio-melgarejo', true);
    expect(m.find((g) => g.titulo === 'Negocio')?.opciones.map((o) => o.texto)).toEqual(['Mis negocios', 'Resumen']);
    expect(m.find((g) => g.titulo === 'Más del negocio')?.opciones[0].parametros).toEqual({ negocio: 'estudio-melgarejo' });
    expect(activas(m)).toEqual(['Resumen']);
  });

  it('fuera de un negocio queda el menú de siempre', () => {
    const m = menuLateral(dueno, null, '/admin/negocios', true);
    expect(m.map((g) => g.titulo)).toEqual(['Día a día', 'Negocios', 'El sitio', 'Personas y números']);
    expect(activas(m)).toEqual(['Mis negocios']);
  });

  it('marca una sola sección: la más específica', () => {
    const s = seccionesDe({ ...salon, modulos: ['agenda', 'escolar'] });
    const de = (r: string) => seccionDeRuta(s, salon.slug, '/admin/negocios/estudio-melgarejo' + r);
    expect(de('/cobros')).toBe('cobros');
    expect(de('/cobros/configuracion')).toBe('cobros-config');
    expect(de('/escolar')).toBe('escolar');
    expect(de('/escolar/alumnos/7/boleta')).toBe('escolar-alumnos');
    expect(de('/productos/12?x=1')).toBe('catalogo');
    expect(seccionDeRuta(s, salon.slug, '/admin/negocios/estudio-melgarejo-2')).toBeNull();
  });

  it('reconoce el negocio de la dirección', () => {
    expect(negocioDeRuta('/admin/negocios/autos/fotos?x=1')).toBe('autos');
    expect(negocioDeRuta('/admin/negocios/nuevo')).toBeNull();
    expect(negocioDeRuta('/admin/negocios')).toBeNull();
  });

  it('el acento deja leer texto blanco y Melgarejo usa el verde de su marca', () => {
    expect(acentoDelPanel({ slug: 'estudio-melgarejo', colorPrimario: '#1a1a1a' })).toBe('#4f5c47');
    expect(acentoDelPanel({ slug: 'x', colorPrimario: '#fbf3e6' })).not.toBe('#fbf3e6');
  });
});
