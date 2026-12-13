/**
 * Si el negocio es un sitio de taxis («Sitio Azteca», «Sitio Libertad»…): lo decide el módulo
 * «taxis» que prende el administrador, no el giro.
 */
export function esTaxi(n: { modulos?: readonly string[] | null } | null | undefined): boolean {
  return !!n?.modulos?.includes('taxis');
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
