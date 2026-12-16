import { Circular, NuevaCircular, circularPorWhatsApp, resumenLecturas, revisarCircular, textoPortal } from './portal.model';

const base: Circular = {
  id: 1, titulo: 'Junta', cuerpo: 'El viernes a las 8.', alcance: 'ESCUELA', nivel: null, grupoId: null, alumnoId: null,
  destino: 'Toda la escuela', autor: 'Dirección', publicada: '2026-12-15T15:00:00Z', retirada: null,
  familias: 8, conAcceso: 5, leidas: 3,
};

describe('circulares', () => {
  it('resume quién la ha leído', () => {
    expect(resumenLecturas(base)).toBe('Leída por 3 de 5 con portal · 8 familias');
    expect(resumenLecturas({ ...base, familias: 1, conAcceso: 0, leidas: 0 })).toBe('1 familia · ninguna entra todavía al portal');
    expect(resumenLecturas({ ...base, familias: 0, conAcceso: 0, leidas: 0 })).toBe('Por ahora no va a ninguna familia');
  });

  it('pide lo que le falta antes de publicar', () => {
    const c: NuevaCircular = { titulo: 'Junta', cuerpo: 'Viernes', alcance: 'ESCUELA', nivel: null, grupoId: null, alumnoId: null };
    expect(revisarCircular(c)).toBeNull();
    expect(revisarCircular({ ...c, titulo: ' ' })).toBe('Escribe el título.');
    expect(revisarCircular({ ...c, alcance: 'GRUPO' })).toBe('Elige el grupo.');
    expect(revisarCircular({ ...c, alcance: 'NIVEL' })).toBe('Elige el nivel.');
    expect(revisarCircular({ ...c, alcance: 'ALUMNO', alumnoId: 4 })).toBeNull();
  });

  it('arma el aviso para WhatsApp y el texto del acceso', () => {
    expect(circularPorWhatsApp(base, 'Colegio Juárez')).toBe('Colegio Juárez · Junta\n\nEl viernes a las 8.');
    expect(textoPortal('LIGADO')).toBe('En el portal');
    expect(textoPortal('INVITADO')).toBe('Invitado al portal');
    expect(textoPortal(null)).toBeNull();
  });
});
