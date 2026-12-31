import { DatePipe } from '@angular/common';
import { Component, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { mensajeDeError } from '../admin/autorizacion';
import { ASUNTOS_QUEJA, ESTADOS_QUEJA, AsuntoQueja, TipoQueja, ViajesApi } from './viaje';

/** Quejas y sugerencias del pasajero (con cuenta): mandar una y ver en qué van, con la respuesta del sitio. */
@Component({
  selector: 'app-quejas-taxi',
  imports: [DatePipe],
  template: `
    <section class="quejas" aria-labelledby="t-quejas">
      <h3 id="t-quejas" tabindex="-1">Quejas y sugerencias</h3>
      @if (aviso(); as a) { <p class="listo" role="status">{{ a }}</p> }
      @if (abierto()) {
        <form (submit)="$event.preventDefault(); enviar()">
          <div class="tipos" role="group" aria-label="¿Qué quieres mandar?">
            <button type="button" [class.on]="tipo() === 'QUEJA'" [attr.aria-pressed]="tipo() === 'QUEJA'" (click)="tipo.set('QUEJA')">Queja</button>
            <button type="button" [class.on]="tipo() === 'SUGERENCIA'" [attr.aria-pressed]="tipo() === 'SUGERENCIA'" (click)="tipo.set('SUGERENCIA')">Sugerencia</button>
          </div>
          <label>¿De qué trata?
            <select (change)="asunto.set($any($event.target).value)">
              @for (a of asuntos; track a[0]) { <option [value]="a[0]" [selected]="a[0] === asunto()">{{ a[1] }}</option> }
            </select></label>
          <label>{{ tipo() === 'QUEJA' ? '¿Qué pasó?' : '¿Qué mejorarías?' }}
            <textarea rows="4" maxlength="1000" [value]="texto()" (input)="texto.set($any($event.target).value)"></textarea></label>
          <small>{{ viajeId() ? 'Va ligada a ' + (folio() ? 'tu viaje ' + folio() : 'tu último viaje') + '.' : 'Si es por un viaje, dinos la fecha, la hora y el número de unidad.' }}
            La ve el presidente del sitio con tu nombre y tu teléfono; el chofer no la ve en la app.</small>
          @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
          <div class="fila">
            <button type="submit" class="primario" [disabled]="enviando()">{{ enviando() ? 'Enviando…' : 'Enviar' }}</button>
            <button type="button" (click)="abierto.set(false)">Cancelar</button>
          </div>
        </form>
      } @else {
        <button type="button" (click)="abrir()">Mandar una queja o sugerencia</button>
      }
      @if (mias.value()?.length) {
        <ul>
          @for (q of mias.value(); track q.id) {
            <li>
              <div class="cab"><strong>{{ q.folio }} · {{ q.sitio }}</strong><span class="estado" [attr.data-e]="q.estado">{{ estados[q.estado] }}</span></div>
              <small>{{ q.creado | date: 'd MMM yyyy' }}@if (q.viaje) { · viaje {{ q.viaje }} }</small>
              <p>{{ q.texto }}</p>
              @if (q.respuesta) { <p class="respuesta"><b>Respuesta del sitio:</b> {{ q.respuesta }}</p> }
            </li>
          }
        </ul>
      }
    </section>
  `,
  styles: `
    .quejas { display: grid; gap: .75rem; padding: 1.15rem; background: var(--superficie); border: 1px solid var(--linea); border-radius: 1.1rem; min-width: 0; }
    h3 { margin: 0; font-family: var(--font-display); font-size: 1.2rem; scroll-margin-top: 8.5rem; outline: none; }
    p { margin: 0; line-height: 1.45; overflow-wrap: anywhere; } small { color: var(--tinta-suave); line-height: 1.4; }
    form { display: grid; gap: .7rem; } label { display: grid; gap: .25rem; font-weight: 600; font-size: .92rem; }
    select, textarea { font: inherit; font-size: 1rem; font-weight: 400; padding: .6rem .7rem; border: 1px solid var(--linea); border-radius: .7rem; background: var(--fondo); color: inherit; min-width: 0; }
    button { font: inherit; font-weight: 700; padding: .65rem 1.1rem; border-radius: 999px; border: 1px solid var(--linea); background: var(--superficie); color: inherit; cursor: pointer; justify-self: start; }
    button.on { background: var(--tinta); border-color: var(--tinta); color: var(--fondo); }
    button.primario { background: var(--acento); border-color: var(--acento); color: #fff; } button:disabled { opacity: .6; }
    .tipos, .fila { display: flex; gap: .5rem; flex-wrap: wrap; }
    ul { list-style: none; margin: 0; padding: 0; display: grid; gap: .6rem; }
    li { display: grid; gap: .25rem; padding: .75rem .9rem; border: 1px solid var(--linea); border-radius: .8rem; }
    .cab { display: flex; justify-content: space-between; align-items: center; gap: .5rem; flex-wrap: wrap; }
    .estado { font-size: .8rem; font-weight: 700; padding: .15rem .6rem; border-radius: 999px; background: #dcebfa; color: #1a5a96; }
    .estado[data-e='EN_REVISION'] { background: #fdefd2; color: #8a4b00; } .estado[data-e='RESUELTA'] { background: #e0f1e6; color: #1d6b3c; }
    .respuesta { padding: .55rem .75rem; border-radius: .6rem; background: var(--fondo-alt); }
    .listo { padding: .65rem .85rem; border-radius: .7rem; background: #e0f1e6; color: #1d5b35; font-weight: 600; } .error { color: #b02525; }
  `,
})
export class QuejasTaxi {
  readonly slug = input.required<string>();
  /** El viaje del que se queja, si acaba de terminar uno. */
  readonly viajeId = input<number | null>(null);
  /** Folio de un viaje que eligió en «Mis viajes»; sin él se dice «tu último viaje». */
  readonly folio = input<string | null>(null);

  private readonly api = inject(ViajesApi);
  protected readonly asuntos = Object.entries(ASUNTOS_QUEJA) as [AsuntoQueja, string][];
  protected readonly estados = ESTADOS_QUEJA;
  protected readonly mias = rxResource({ stream: () => this.api.quejas() });
  protected readonly abierto = signal(false);
  protected readonly tipo = signal<TipoQueja>('QUEJA');
  protected readonly asunto = signal<AsuntoQueja>('TRATO');
  protected readonly texto = signal('');
  protected readonly enviando = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly aviso = signal<string | null>(null);

  abrir(): void {
    this.aviso.set(null);
    this.error.set(null);
    this.abierto.set(true);
  }

  protected enviar(): void {
    if (!this.texto().trim()) return this.error.set('Cuéntanos qué pasó.');
    this.enviando.set(true);
    this.error.set(null);
    this.api.quejarse(this.slug(), { tipo: this.tipo(), asunto: this.asunto(), texto: this.texto().trim(), viajeId: this.viajeId() }).subscribe({
      next: (q) => {
        this.enviando.set(false);
        this.abierto.set(false);
        this.texto.set('');
        this.aviso.set(`Recibida con el folio ${q.folio}. Aquí verás la respuesta del sitio.`);
        this.mias.reload();
      },
      error: (e) => {
        this.enviando.set(false);
        this.error.set(mensajeDeError(e));
      },
    });
  }
}
