/** Instagram y Facebook del negocio: el servidor guarda el usuario y los códigos ya revisados. */

const USUARIO = /^[a-z0-9._]{1,30}$/i;
const CODIGO = /^[A-Za-z0-9_-]{5,40}$/;

export function esUsuarioInstagram(u: string | null | undefined): u is string {
  return !!u && USUARIO.test(u);
}

export function esCodigoInstagram(c: string | null | undefined): c is string {
  return !!c && CODIGO.test(c);
}

export function perfilInstagram(usuario: string): string {
  return `https://www.instagram.com/${usuario}/`;
}

export function enlaceVideoInstagram(codigo: string): string {
  return `https://www.instagram.com/p/${codigo}/`;
}

/** Dirección del reproductor de Instagram para un iframe (sin el script embed.js). */
export function embedInstagram(codigo: string): string {
  return `https://www.instagram.com/p/${codigo}/embed/`;
}

/** Solo enlaces https de facebook.com (el servidor ya los limpia; esto protege lo que llegue). */
export function esFacebook(url: string | null | undefined): url is string {
  return !!url && /^https:\/\/www\.facebook\.com\/[^\s"'<>]+$/.test(url);
}
