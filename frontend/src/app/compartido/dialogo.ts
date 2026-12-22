import { Injectable, signal } from '@angular/core';

/**
 * Diálogos del sitio en lugar de confirm(), alert() y prompt() del navegador, que muestran
 * "sierrasurenlinea.com.mx dice", no siguen el diseño, no muestran emojis en todos los equipos
 * y en algunos celulares (o en la app instalada) se bloquean. Uso:
 *
 *   if (!(await this.dialogo.confirmar('¿Marcar falta a Juan hoy?', { titulo: 'Marcar falta', peligro: true }))) return;
 *   await this.dialogo.avisar('No se pudo reembolsar.');
 *   const motivo = await this.dialogo.pedirTexto('¿Por qué se cancela?', { obligatorio: true });
 *
 * Los dibuja <app-dialogo> (componente DialogoSitio), que vive una sola vez en app.html.
 */
export interface OpcionesDialogo {
  titulo?: string;
  /** Texto del botón principal. */
  aceptar?: string;
  /** Texto del botón para salir (no aplica en avisar). */
  cancelar?: string;
  /** Acción que borra, cancela o no se puede deshacer: el botón principal se pinta de rojo. */
  peligro?: boolean;
}

export interface OpcionesTexto extends OpcionesDialogo {
  valor?: string;
  placeholder?: string;
  etiqueta?: string;
  /** No deja aceptar con el campo vacío. */
  obligatorio?: boolean;
  /** Campo de contraseña, con el ojo para ver lo tecleado. */
  contrasena?: boolean;
  /** Varias líneas (motivos largos). */
  multilinea?: boolean;
  maximo?: number;
}

export type TipoDialogo = 'confirmar' | 'avisar' | 'texto';

export interface PeticionDialogo {
  tipo: TipoDialogo;
  mensaje: string;
  opciones: OpcionesTexto;
  responder: (valor: boolean | string | null) => void;
}

@Injectable({ providedIn: 'root' })
export class Dialogo {
  private readonly fila: PeticionDialogo[] = [];
  /** El diálogo que se está mostrando (los demás esperan su turno). */
  readonly actual = signal<PeticionDialogo | null>(null);

  /** true si la persona acepta; false si cancela, cierra o presiona Esc. */
  confirmar(mensaje: string, opciones: OpcionesDialogo = {}): Promise<boolean> {
    return this.pedir<boolean>('confirmar', mensaje, opciones, (v) => v === true);
  }

  /** Mensaje con un solo botón. */
  avisar(mensaje: string, opciones: OpcionesDialogo = {}): Promise<void> {
    return this.pedir<void>('avisar', mensaje, opciones, () => undefined);
  }

  /** El texto escrito (sin espacios a los lados); null si cancela. */
  pedirTexto(mensaje: string, opciones: OpcionesTexto = {}): Promise<string | null> {
    return this.pedir<string | null>('texto', mensaje, opciones, (v) => (typeof v === 'string' ? v.trim() : null));
  }

  /** Lo llama el componente al cerrar el diálogo. */
  responder(valor: boolean | string | null): void {
    const p = this.actual();
    if (!p) return;
    this.actual.set(null);
    p.responder(valor);
    // El siguiente, si había, en otra vuelta para que el <dialog> se cierre y vuelva a abrir.
    queueMicrotask(() => this.siguiente());
  }

  private pedir<T>(tipo: TipoDialogo, mensaje: string, opciones: OpcionesTexto,
                   convertir: (v: boolean | string | null) => T): Promise<T> {
    return new Promise<T>((resolve) => {
      this.fila.push({ tipo, mensaje, opciones, responder: (v) => resolve(convertir(v)) });
      if (!this.actual()) this.siguiente();
    });
  }

  private siguiente(): void {
    if (this.actual()) return;
    const p = this.fila.shift();
    if (p) this.actual.set(p);
  }
}
