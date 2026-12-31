import { Component, inject, input, output, signal } from '@angular/core';
import { mensajeDeError } from '../admin/autorizacion';
import { ViajeTaxi, ViajesApi } from './viaje';

const TEXTOS = ['', 'Muy malo', 'Malo', 'Regular', 'Bueno', 'Excelente'];

/** De 1 a 5 estrellas y un comentario opcional para un viaje terminado; una sola vez. */
@Component({
  selector: 'app-calificar-viaje',
  template: `
    @if (viaje().calificacion; as c) {
      <p class="gracias" role="status">Calificaste este viaje con {{ c }} de 5. ¡Gracias!</p>
    } @else {
      <form (submit)="$event.preventDefault(); enviar()">
        <fieldset>
          <legend>¿Cómo estuvo tu viaje{{ viaje().chofer ? ' con ' + viaje().chofer!.nombre : '' }}?</legend>
          <div class="estrellas">
            @for (n of [1, 2, 3, 4, 5]; track n) {
              <label [class.on]="n <= estrellas()"><input type="radio" name="estrellas-{{ viaje().id }}" [value]="n" [checked]="n === estrellas()"
                (change)="estrellas.set(n)" [attr.aria-label]="n + ' de 5, ' + textos[n]" /><span aria-hidden="true">★</span></label>
            }
            <b>{{ textos[estrellas()] }}</b>
          </div>
        </fieldset>
        @if (estrellas()) {
          <label class="comentario">Comentario (opcional)
            <textarea rows="2" maxlength="300" [value]="comentario()" (input)="comentario.set($any($event.target).value)"></textarea></label>
          <button type="submit" [disabled]="enviando()">{{ enviando() ? 'Enviando…' : 'Enviar calificación' }}</button>
          <small>La ve el presidente del sitio. El chofer solo ve su promedio.</small>
        }
        @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
      </form>
    }
  `,
  styles: `
    form { display: grid; gap: .6rem; }
    fieldset { border: 0; margin: 0; padding: 0; min-width: 0; }
    legend { font-weight: 700; padding: 0; margin-bottom: .2rem; }
    .estrellas { display: flex; align-items: center; flex-wrap: wrap; }
    .estrellas label { position: relative; cursor: pointer; font-size: 2.3rem; line-height: 1; padding: .2rem .25rem; color: color-mix(in srgb, var(--tinta) 28%, transparent); }
    .estrellas label.on { color: #e08a00; }
    .estrellas input { position: absolute; inset: 0; width: 100%; height: 100%; margin: 0; opacity: 0; cursor: pointer; }
    .estrellas label:has(input:focus-visible) { outline: 3px solid var(--acento-texto); border-radius: .4rem; }
    .estrellas b { margin-left: .5rem; }
    .comentario { display: grid; gap: .25rem; font-weight: 600; font-size: .9rem; }
    textarea { font: inherit; font-size: 1rem; font-weight: 400; padding: .6rem .7rem; border: 1px solid var(--linea); border-radius: .7rem; background: var(--fondo); color: inherit; resize: vertical; }
    button { justify-self: start; font: inherit; font-weight: 700; padding: .7rem 1.2rem; border: 0; border-radius: 999px; background: var(--acento); color: #fff; cursor: pointer; }
    button:disabled { opacity: .6; }
    small { color: var(--tinta-suave); } p { margin: 0; }
    .gracias { font-weight: 600; } .error { color: #b02525; }
  `,
})
export class CalificarViaje {
  readonly viaje = input.required<Pick<ViajeTaxi, 'id' | 'calificacion' | 'chofer'>>();
  /** Clave del viaje si se pidió sin cuenta. */
  readonly clave = input<string | null>(null);
  readonly hecho = output<ViajeTaxi>();

  private readonly api = inject(ViajesApi);
  protected readonly textos = TEXTOS;
  protected readonly estrellas = signal(0);
  protected readonly comentario = signal('');
  protected readonly enviando = signal(false);
  protected readonly error = signal<string | null>(null);

  protected enviar(): void {
    if (!this.estrellas()) return;
    this.enviando.set(true);
    this.error.set(null);
    this.api.calificar(this.viaje().id, this.clave(), this.estrellas(), this.comentario().trim() || null).subscribe({
      next: (v) => {
        this.enviando.set(false);
        this.hecho.emit(v);
      },
      error: (e) => {
        this.enviando.set(false);
        this.error.set(mensajeDeError(e));
      },
    });
  }
}
