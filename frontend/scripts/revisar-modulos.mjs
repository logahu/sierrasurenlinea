// Paso 8b del refactor: el panel (src/app/admin) sigue las mismas reglas que el backend.
//  - Los módulos no se importan entre sí.
//  - El núcleo del panel (la raíz y negocios, catalogo, usuarios, sitio) no importa módulos;
//    solo el armado del panel (rutas, marco e inicio) junta los módulos.
// Corre antes de cada build (npm run build → prebuild). Sin dependencias: solo Node.
import { readFileSync, readdirSync, statSync } from 'node:fs';
import { dirname, join, relative, resolve, sep } from 'node:path';
import { fileURLToPath } from 'node:url';

const ADMIN = resolve(dirname(fileURLToPath(import.meta.url)), '../src/app/admin');
const MODULOS = new Set(['agenda', 'cobros', 'escolar', 'lealtad', 'pedidos', 'publicidad', 'tablero', 'taxis', 'tianguis']);
const ARMADO = new Set(['admin.routes.ts', 'panel-layout.ts', 'inicio-panel.ts']);

function archivos(dir) {
  return readdirSync(dir).flatMap((n) => {
    const p = join(dir, n);
    return statSync(p).isDirectory() ? archivos(p) : p.endsWith('.ts') ? [p] : [];
  });
}

/** Carpeta de primer nivel dentro de admin ('' = la raíz), o null si queda fuera del panel. */
function carpeta(archivo) {
  const r = relative(ADMIN, archivo);
  if (r.startsWith('..')) return null;
  const partes = r.split(sep);
  return partes.length > 1 ? partes[0] : '';
}

const errores = [];
for (const archivo of archivos(ADMIN)) {
  const mia = carpeta(archivo);
  const texto = readFileSync(archivo, 'utf8');
  for (const m of texto.matchAll(/(?:from|import)\s*\(?\s*['"](\.{1,2}\/[^'"]+)['"]/g)) {
    const suya = carpeta(resolve(dirname(archivo), m[1]));
    if (suya === null || suya === mia || !MODULOS.has(suya)) continue;
    const nombre = relative(ADMIN, archivo);
    if (MODULOS.has(mia)) {
      errores.push(`${nombre}: el módulo «${mia}» no puede usar el módulo «${suya}» (${m[1]})`);
    } else if (!(mia === '' && ARMADO.has(nombre))) {
      errores.push(`${nombre}: el núcleo del panel no puede usar el módulo «${suya}» (${m[1]})`);
    }
  }
}

if (errores.length) {
  console.error('Reglas de módulos del panel (scripts/revisar-modulos.mjs):\n  ' + errores.join('\n  '));
  console.error('Mueve lo compartido al núcleo del panel (src/app/admin o negocios/catalogo/usuarios/sitio).');
  process.exit(1);
}
console.log('Módulos del panel: sin cruces.');
