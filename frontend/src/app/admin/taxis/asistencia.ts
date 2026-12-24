import { EstadoChofer, EstadoDia, FilaLista, TipoMovimiento } from './taxis.api';

/** Texto y color de cada estado del chofer. */
export const ESTADOS: Record<EstadoChofer, { texto: string; clase: string }> = {
  SIN_LISTA: { texto: 'Sin lista', clase: 'gris' },
  EN_SERVICIO: { texto: 'En servicio', clase: 'verde' },
  OCUPADO: { texto: 'Ocupado', clase: 'azul' },
  COMIDA: { texto: 'Comida', clase: 'ambar' },
  PERMISO: { texto: 'Permiso', clase: 'azul' },
  FALTA: { texto: 'Falta', clase: 'rojo' },
  TERMINO: { texto: 'Terminó', clase: 'gris' },
};

/** Botón de cada movimiento (el de LLEGADA depende de cómo va el día). */
export function textoAccion(tipo: TipoMovimiento, estado: EstadoChofer | undefined): string {
  switch (tipo) {
    case 'LLEGADA':
      return estado === 'FALTA' ? 'Llegó tarde' : estado === 'TERMINO' ? 'Regresó' : 'Presente';
    case 'FALTA':
      return 'Falta';
    case 'COMIDA':
      return 'Hora de comida';
    case 'PERMISO':
      return 'Permiso';
    case 'REGRESO':
      return estado === 'OCUPADO' ? 'Marcar libre' : 'Reactivar servicio';
    case 'OCUPADO':
      return 'Ocupado';
    case 'SALIDA':
      return 'Terminar turno';
  }
}

/** «14:35» en la hora de Miahuatlán. */
export function hora(iso: string): string {
  return new Intl.DateTimeFormat('es-MX', { hour: '2-digit', minute: '2-digit', hour12: false, timeZone: 'America/Mexico_City' })
    .format(new Date(iso));
}

/** Minutos para que termine la hora de comida (negativo: ya se pasó). */
export function minutosParaRegresar(vence: string, ahora: number): number {
  return Math.ceil((Date.parse(vence) - ahora) / 60_000);
}

/** A los cuántos minutos se le pregunta al chofer si sigue ocupado. */
export const PREGUNTAR_OCUPADO = 20;

/** Minutos que lleva ocupado; 0 si no lo está. */
export function minutosOcupado(d: EstadoDia, ahora: number): number {
  return d.estado === 'OCUPADO' && d.desde ? Math.max(0, Math.floor((ahora - Date.parse(d.desde)) / 60_000)) : 0;
}

/** Servicios por fuera de la app (la parada, una llamada) que lleva hoy el sitio. */
export function serviciosPorFuera(filas: FilaLista[]): number {
  return filas.reduce((n, f) => n + (f.dia?.movimientos.filter((m) => m.tipo === 'OCUPADO').length ?? 0), 0);
}

/** Una línea con cómo va el día: «Comiendo desde 14:00 · regresa 15:00 (faltan 12 min)». */
export function detalleDia(d: EstadoDia, ahora: number): string {
  const desde = d.desde ? hora(d.desde) : '';
  switch (d.estado) {
    case 'SIN_LISTA':
      return 'Todavía no le pasan lista';
    case 'EN_SERVICIO':
      return `En servicio desde las ${desde}` + (d.comidaUsada ? ' · ya comió' : '');
    case 'OCUPADO':
      return `Ocupado desde las ${desde} (${minutosOcupado(d, ahora)} min)` + (d.motivo ? `: ${d.motivo}` : '');
    case 'COMIDA': {
      const m = minutosParaRegresar(d.comidaVence!, ahora);
      return `Comiendo desde las ${desde} · regresa a las ${hora(d.comidaVence!)} ` +
        (m >= 0 ? `(faltan ${m} min)` : `(se pasó ${-m} min)`);
    }
    case 'PERMISO':
      return `Permiso desde las ${desde}` + (d.motivo ? `: ${d.motivo}` : '');
    case 'FALTA':
      return `Falta (marcada a las ${desde})`;
    case 'TERMINO':
      return `Terminó su turno a las ${desde}`;
  }
}

/** Cuántos choferes hay en cada estado (para el encabezado del pase de lista). */
export function conteo(filas: FilaLista[]): Record<EstadoChofer, number> {
  const c: Record<EstadoChofer, number> = { SIN_LISTA: 0, EN_SERVICIO: 0, OCUPADO: 0, COMIDA: 0, PERMISO: 0, FALTA: 0, TERMINO: 0 };
  for (const f of filas) if (f.dia) c[f.dia.estado]++;
  return c;
}
