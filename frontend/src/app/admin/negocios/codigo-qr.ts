import qrcode from 'qrcode-generator';

export type DestinoQr = 'agendar' | 'resena';
const SITIO = 'https://sierrasurenlinea.com.mx';

/** Lo que lleva el código: pasa por /qr/… para contar el escaneo; `de=qr` lo pone en el origen de las visitas. */
export function enlaceQr(slug: string, destino: DestinoQr): string {
  return `${SITIO}/qr/${slug}/${destino}?de=qr`;
}

/** El código como cuadrícula: true = cuadro oscuro. Corrección M: se lee aunque esté algo maltratado. */
export function modulosQr(texto: string): boolean[][] {
  const q = qrcode(0, 'M');
  q.addData(texto);
  q.make();
  const n = q.getModuleCount();
  return Array.from({ length: n }, (_, f) => Array.from({ length: n }, (_, c) => q.isDark(f, c)));
}

/** Trazo para un <path> de SVG, un cuadro por unidad y con el margen blanco de 4 que pide la norma. */
export function trazoQr(modulos: boolean[][]): { trazo: string; lado: number } {
  const trazo = modulos.flatMap((fila, f) => fila.map((on, c) => (on ? `M${c + 4} ${f + 4}h1v1h-1z` : ''))).join('');
  return { trazo, lado: modulos.length + 8 };
}

/** Cartel listo para imprimir (PNG de 1200 × 1600): nombre del negocio, el código y qué hacer. */
export function dibujarCartel(lienzo: HTMLCanvasElement, d: { negocio: string; titulo: string; nota: string; color: string; modulos: boolean[][] }): void {
  lienzo.width = 1200;
  lienzo.height = 1600;
  const g = lienzo.getContext('2d')!;
  g.fillStyle = '#fff';
  g.fillRect(0, 0, 1200, 1600);
  g.fillStyle = d.color;
  g.fillRect(0, 0, 1200, 40);
  g.textAlign = 'center';
  g.fillStyle = '#1c1512';
  const texto = (t: string, y: number, tam: number, fuente: string) => {
    let px = tam;
    do g.font = `${fuente.startsWith('Fraunces') ? 700 : 500} ${px}px ${fuente}`;
    while (g.measureText(t).width > 1080 && (px -= 2) > 20);
    g.fillText(t, 600, y);
  };
  texto(d.negocio, 190, 88, 'Fraunces, Georgia, serif');
  texto(d.titulo, 1390, 72, 'Fraunces, Georgia, serif');
  texto(d.nota, 1470, 42, '"DM Sans", system-ui, sans-serif');
  // Cuadros de tamaño entero: si caen entre pixeles el código sale borroso.
  const n = d.modulos.length;
  const u = Math.floor(960 / n);
  const x0 = Math.round((1200 - u * n) / 2);
  const y0 = 280 + Math.round((960 - u * n) / 2);
  g.fillStyle = '#000';
  d.modulos.forEach((fila, f) => fila.forEach((on, c) => on && g.fillRect(x0 + c * u, y0 + f * u, u, u)));
}
