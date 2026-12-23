import { Resource } from '@angular/core';

/**
 * El valor de una petición, o nada si aún no llega o falló. Leer `value()` después de un error lanza
 * una excepción: la pantalla deja de dibujarse y se queda en «Cargando…» en vez de mostrar el aviso.
 */
export function valorDe<T>(r: Resource<T | undefined>): T | undefined {
  return r.hasValue() ? r.value() : undefined;
}
