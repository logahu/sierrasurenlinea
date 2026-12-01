/** Giro de los sitios de taxis: cada sitio («Sitio Azteca», «Sitio Libertad»…) es un negocio de este giro. */
export const GIRO_TAXI = 'transporte';

/** Si el negocio es un sitio de taxis. Acepta el giro como slug (panel) o como objeto (sitio público). */
export function esTaxi(n: { giro?: string | { slug: string } | null } | null | undefined): boolean {
  const g = n?.giro;
  return (typeof g === 'string' ? g : g?.slug) === GIRO_TAXI;
}

/** Mensaje de WhatsApp para pedir un taxi, listo para completar. */
export function mensajeTaxi(sitio: string, origen: string, destino: string, referencia: string, cuando: string): string {
  const l = [`Hola ${sitio}, quiero un taxi.`];
  l.push(`*Recogerme en:* ${origen.trim() || '(colonia o dirección)'}`);
  if (referencia.trim()) l.push(`*Referencia:* ${referencia.trim()}`);
  l.push(`*Voy a:* ${destino.trim() || '(destino)'}`);
  l.push(`*Cuándo:* ${cuando.trim() || 'Ahora'}`);
  return l.join('\n');
}
