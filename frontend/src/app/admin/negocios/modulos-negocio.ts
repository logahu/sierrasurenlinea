import { Component, inject, input, output, signal } from '@angular/core';
import { AdminApi } from '../admin.api';
import { Modulo, NegocioAdmin } from '../admin.model';
import { mensajeDeError } from '../autorizacion';
import { MODULOS } from './nuevo-negocio';

/** Interruptores de los módulos de un negocio (solo el administrador los ve). */
@Component({
  selector: 'app-modulos-negocio',
  template: `
    <section class="ficha modulos" aria-labelledby="titulo-modulos">
      <h2 id="titulo-modulos" class="subtitulo">Módulos</h2>
      <p class="ayuda">Lo que contrató este negocio. Al apagar uno, su pantalla deja de funcionar; la configuración se conserva.</p>
      <ul>
        @for (m of modulos; track m.clave) {
          @let activo = (negocio().modulos ?? []).includes(m.clave);
          <li>
            <span class="texto"><strong>{{ m.nombre }}</strong><small>{{ m.ayuda }}</small></span>
            <button type="button" role="switch" class="interruptor" [attr.aria-checked]="activo" [class.prendido]="activo"
                    [disabled]="cambiando() === m.clave" [attr.aria-label]="m.nombre"
                    (click)="cambiar(m.clave, !activo)">
              {{ activo ? 'Prendido' : 'Apagado' }}
            </button>
          </li>
        }
      </ul>
      @if (error()) {
        <p class="error" role="alert">{{ error() }}</p>
      }
    </section>
  `,
  styles: `
    .modulos ul { list-style: none; margin: 0; padding: 0; }
    .modulos li { display: flex; align-items: center; gap: .75rem; padding: .65rem 0; border-top: 1px solid var(--linea); }
    .modulos li:first-child { border-top: 0; }
    .texto { flex: 1; display: grid; gap: .1rem; min-width: 0; }
    .interruptor {
      flex: none; min-width: 6.5rem; padding: .4rem .8rem; border-radius: 999px; border: 1px solid var(--linea);
      background: transparent; font: inherit; font-weight: 600; cursor: pointer;
    }
    .interruptor.prendido { background: var(--panel-acento); border-color: var(--panel-acento); color: #fff; }
    .interruptor:disabled { opacity: .6; cursor: progress; }
  `,
})
export class ModulosNegocio {
  readonly negocio = input.required<NegocioAdmin>();
  /** El negocio con sus módulos ya cambiados. */
  readonly cambiado = output<NegocioAdmin>();
  private readonly api = inject(AdminApi);
  protected readonly modulos = MODULOS;
  protected readonly cambiando = signal<Modulo | null>(null);
  protected readonly error = signal<string | null>(null);

  protected cambiar(m: Modulo, activo: boolean): void {
    this.error.set(null);
    this.cambiando.set(m);
    this.api.cambiarModulo(this.negocio().slug, m, activo).subscribe({
      next: (n) => {
        this.cambiando.set(null);
        this.cambiado.emit(n);
      },
      error: (e) => {
        this.cambiando.set(null);
        this.error.set(mensajeDeError(e));
      },
    });
  }
}
