// Angular mete un script chico dentro de index.html para activar los estilos. La política de contenido
// (public/_headers) solo deja correr los scripts cuyo hash conoce: si al actualizar Angular cambia,
// el sitio se quedaría sin estilos. Corre después de cada build (npm run build → postbuild).
import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const sitio = resolve(dirname(fileURLToPath(import.meta.url)), '../dist/frontend/browser');
const html = readFileSync(resolve(sitio, 'index.html'), 'utf8');
const cabeceras = readFileSync(resolve(sitio, '_headers'), 'utf8');

const faltan = [...html.matchAll(/<script(?![^>]*\ssrc=)[^>]*>([\s\S]*?)<\/script>/g)]
  .map((m) => `'sha256-${createHash('sha256').update(m[1]).digest('base64')}'`)
  .filter((hash) => !cabeceras.includes(hash));

if (faltan.length || /\son[a-z]+="/.test(html)) {
  console.error('index.html trae código que la política de public/_headers no permite.');
  if (faltan.length) console.error('Agrega (o cambia) en script-src: ' + faltan.join(' '));
  process.exit(1);
}
console.log('Cabeceras: los scripts de index.html están permitidos.');
