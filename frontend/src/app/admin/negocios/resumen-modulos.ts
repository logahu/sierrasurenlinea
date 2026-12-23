import { InjectionToken, Type } from '@angular/core';
import { Modulo } from '../admin.model';

/**
 * Lo que cada módulo muestra arriba del resumen de un negocio (recibe `slug`). Lo registra el armado del
 * panel (admin.routes.ts), para que el núcleo no dependa de los módulos; se descarga solo si está prendido.
 */
export type ResumenesDeModulos = Partial<Record<Modulo, () => Promise<Type<unknown>>>>;
export const RESUMENES_DE_MODULOS = new InjectionToken<ResumenesDeModulos>('resúmenes de los módulos', { factory: () => ({}) });
