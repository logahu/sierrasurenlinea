import { Component, ElementRef, effect, input, output, signal, viewChild } from '@angular/core';
import { hora } from '../admin/taxis/asistencia';
import { MensajeViaje, QuienEscribe } from './viaje';

/** Mensajes del viaje entre el pasajero, el chofer y la base, con respuestas rápidas. */
@Component({
  selector: 'app-chat-viaje',
  template: `
    <div class="chat">
      <div class="mensajes" #caja role="log" aria-live="polite" aria-label="Mensajes del viaje">
        @for (m of mensajes(); track m.id) {
          <p class="m" [class.mio]="m.de === yo()" [attr.data-de]="m.de">
            @if (m.de !== yo()) { <b>{{ nombres()[m.de] }}</b> }
            {{ m.texto }} <small>{{ hora(m.creado) }}</small>
          </p>
        } @empty {
          <p class="vacio">{{ vacio() }}</p>
        }
      </div>
      @if (abierto()) {
        <div class="rapidos">
          @for (r of rapidos(); track r) {
            <button type="button" (click)="mandar(r)" [disabled]="ocupado()">{{ r }}</button>
          }
        </div>
        <form (submit)="$event.preventDefault(); mandar(texto())">
          <input maxlength="300" [value]="texto()" (input)="texto.set($any($event.target).value)" placeholder="Escribe un mensaje…"
                 aria-label="Mensaje" />
          <button type="submit" [disabled]="ocupado() || !texto().trim()">Enviar</button>
        </form>
      }
    </div>
  `,
  styles: `
    .chat { display: grid; gap: .5rem; }
    .mensajes { display: flex; flex-direction: column; gap: .35rem; max-height: 16rem; overflow-y: auto; padding: .4rem;
      background: color-mix(in srgb, var(--linea, #e5ddd2) 35%, transparent); border-radius: .75rem; }
    .m { margin: 0; max-width: 85%; padding: .4rem .65rem; border-radius: .8rem; background: var(--superficie, #fff);
      border: 1px solid var(--linea, #e5ddd2); align-self: flex-start; }
    .m.mio { align-self: flex-end; background: #dcf8c6; border-color: #b7e4a0; color: #1b1b1b; }
    .m[data-de='BASE']:not(.mio) { background: #fff7ed; border-color: #fdba74; color: #1b1b1b; }
    .m b { display: block; font-size: .75rem; }
    .m small { font-size: .7rem; opacity: .65; margin-left: .3rem; }
    .vacio { margin: 0; text-align: center; font-size: .85rem; color: var(--tinta-suave, #6b6259); padding: .5rem; }
    .rapidos { display: flex; flex-wrap: wrap; gap: .35rem; }
    .rapidos button { font: inherit; font-size: .82rem; padding: .3rem .7rem; border-radius: 999px; border: 1px solid var(--linea, #d8cfc4);
      background: var(--superficie, #fff); color: inherit; cursor: pointer; }
    form { display: flex; gap: .4rem; }
    form input { flex: 1; font: inherit; padding: .55rem .75rem; border: 1px solid var(--linea, #d8cfc4); border-radius: 999px; min-width: 0; }
    form button { font: inherit; font-weight: 700; padding: .5rem 1rem; border-radius: 999px; border: 0; background: #2b8a3e; color: #fff; cursor: pointer; }
    form button:disabled { opacity: .5; }
  `,
})
export class ChatViaje {
  readonly mensajes = input<MensajeViaje[]>([]);
  readonly yo = input.required<QuienEscribe>();
  readonly nombres = input<Record<QuienEscribe, string>>({ PASAJERO: 'Pasajero', CHOFER: 'Chofer', BASE: 'Base' });
  readonly rapidos = input<string[]>([]);
  readonly abierto = input(true);
  readonly ocupado = input(false);
  readonly vacio = input('Sin mensajes todavía.');
  readonly enviar = output<string>();

  protected readonly texto = signal('');
  protected readonly hora = hora;
  private readonly caja = viewChild<ElementRef<HTMLElement>>('caja');

  constructor() {
    // Baja al último mensaje cuando llega uno nuevo.
    effect(() => {
      const n = this.mensajes().length;
      const c = this.caja()?.nativeElement;
      if (c && n) queueMicrotask(() => (c.scrollTop = c.scrollHeight));
    });
  }

  protected mandar(t: string): void {
    const x = t.trim();
    if (!x) return;
    this.enviar.emit(x);
    this.texto.set('');
  }
}
