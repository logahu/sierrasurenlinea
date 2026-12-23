import { Component, inject, input, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { mensajeDeError } from '../admin/autorizacion';
import { AvisoEscolarFila } from '../escuela/aviso-escolar';
import { EscuelaClienteApi } from '../escuela/escuela.api';
import { MiEscuela, codigoLegible, sinLeer } from '../escuela/escuela.model';

/**
 * Mi escuela (portal de padres): los hijos a los que la cuenta tiene acceso y las circulares de sus
 * escuelas. El acceso se da con el código que manda la escuela; llega en el enlace (?codigo=…) o se
 * escribe a mano.
 */
@Component({
  selector: 'app-escuela-cliente-page',
  imports: [RouterLink, AvisoEscolarFila],
  styleUrl: './cuenta.scss',
  styles: `
    .volver { font-size: .9rem; }
    .hijos { list-style: none; margin: 0; padding: 0; display: grid; gap: .6rem; }
    .hijos a { display: grid; grid-template-columns: 1fr auto; gap: .15rem 1rem; padding: .8rem 1rem; border: 1px solid var(--linea);
               border-radius: .95rem; color: var(--tinta); text-decoration: none; background: var(--fondo); font-weight: 400; }
    .hijos strong { font-size: 1.05rem; }
    .hijos a:hover, .hijos a:focus-visible { border-color: var(--follaje); }
    .hijos small { color: var(--tinta-suave); }
    .pendientes { color: light-dark(#c0392b, #ff8a7c); font-weight: 700; font-size: .85rem; align-self: center; }
    .codigo input { text-transform: uppercase; letter-spacing: .12em; font-family: ui-monospace, monospace; font-size: 1.1rem; }
    .oculto { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
    .avisos { list-style: none; margin: 0; padding: 0; display: grid; gap: .5rem; }
  `,
  template: `
    <section class="tarjeta-cuenta ancha">
      <p class="volver"><a routerLink="/cuenta">← Mi cuenta</a></p>
      <h1>Mi escuela</h1>
      <p class="intro">Calificaciones, asistencia, pagos y avisos de tus hijos, en las escuelas que usan Sierra Sur en Línea.</p>

      @if (datos(); as d) {
        @if (d.hijos.length) {
          <h2 class="oculto">Mis hijos</h2>
          <ul class="hijos">
            @for (h of d.hijos; track h.alumnoId) {
              <li><a [routerLink]="['/cuenta/escuela', h.alumnoId]">
                <strong>{{ h.nombre }}</strong>
                @if (sinLeer(h.avisosSinLeer); as s) { <span class="pendientes">{{ s }}</span> } @else { <span></span> }
                <small>{{ h.escuela }}@if (h.grupo) { · {{ h.grupo }} }</small>
              </a></li>
            }
          </ul>

          <h2>Avisos de la escuela</h2>
          <ul class="avisos">
            @for (a of d.avisos; track a.id) {
              <li><app-aviso-escolar-fila [aviso]="a" (leido)="escuela.reload()" /></li>
            } @empty {
              <li class="nota">Por ahora no hay avisos.</li>
            }
          </ul>
        }

        <h2>{{ d.hijos.length ? '¿Otra escuela u otro hijo?' : 'Entra con el código de la escuela' }}</h2>
        <p class="nota">La escuela te manda un código por WhatsApp. Sirve una sola vez, vence en 7 días y solo funciona con una cuenta
          que tenga el mismo teléfono que la escuela tiene registrado para ti.</p>
        <form class="codigo" (submit)="$event.preventDefault(); vincular()" novalidate>
          <label>Código <input type="text" autocomplete="one-time-code" maxlength="12" placeholder="ABCD-2345"
                               [value]="escrito()" (input)="escrito.set($any($event.target).value)" /></label>
          @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
          @if (listo(); as l) { <p class="exito" role="status">{{ l }}</p> }
          <button type="submit" class="btn primario" [disabled]="ocupado()">Entrar a la escuela</button>
        </form>
      } @else if (escuela.error(); as e) {
        <p class="error" role="alert">{{ mensaje(e) }}</p>
      } @else {
        <p class="nota">Cargando…</p>
      }
    </section>
  `,
})
export class EscuelaClientePage {
  /** El código del enlace que mandó la escuela. */
  readonly codigo = input<string | undefined>();

  private readonly api = inject(EscuelaClienteApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly sinLeer = sinLeer;

  protected readonly escuela = rxResource({ stream: () => this.api.miEscuela() });
  /** Lo último que dijo el servidor (al cargar o al usar un código). */
  protected readonly datos = linkedSignal<MiEscuela | undefined>(() => this.escuela.value());
  protected readonly escrito = linkedSignal(() => codigoLegible(this.codigo() ?? ''));
  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly listo = signal<string | null>(null);

  protected vincular(): void {
    const codigo = codigoLegible(this.escrito());
    if (!codigo) {
      this.error.set('Escribe el código que te dio la escuela.');
      return;
    }
    const antes = this.datos()?.hijos.length ?? 0;
    this.ocupado.set(true);
    this.error.set(null);
    this.listo.set(null);
    this.api.vincular(codigo).subscribe({
      next: (d) => {
        this.ocupado.set(false);
        this.datos.set(d);
        this.escrito.set('');
        const nuevos = d.hijos.length - antes;
        this.listo.set(nuevos > 0 ? `Listo: ya ves a ${nuevos === 1 ? 'un hijo más' : nuevos + ' hijos más'}.` : 'Listo: tu cuenta quedó ligada.');
      },
      error: (e: unknown) => {
        this.ocupado.set(false);
        this.error.set(mensajeDeError(e));
      },
    });
  }
}
