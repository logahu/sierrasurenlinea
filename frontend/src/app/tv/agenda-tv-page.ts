import { Component, computed, input } from '@angular/core';
import { ESTILOS_TV, diaLegible, pantallaTv } from './pantalla';
import { AgendaTv, columnas, dentroDeHorario, horaLegible } from './tv.model';

/** La agenda de hoy en la TV del negocio: quién atiende ahora y quién sigue, sin datos del cliente. */
@Component({
  selector: 'app-agenda-tv-page',
  template: `
    @if (tv.cancelada(); as m) {
      <section class="centro"><h1>Pantalla cancelada</h1><p>{{ m }}</p></section>
    } @else if (tv.datos(); as d) {
      <header class="cabeza">
        <i [style.background]="d.color" aria-hidden="true">{{ d.negocio.charAt(0) }}</i>
        <div><h1>{{ d.negocio }}</h1><p>{{ dia() }}</p></div>
        <span class="reloj">{{ hora().slice(0, -3) }}<small>{{ hora().slice(-2) }}</small></span>
      </header>
      @if (tv.sinConexion()) { <p class="sin" role="status">Sin conexión. Se muestra lo último que llegó; se actualiza sola al volver.</p> }
      @if (!d.horario && !hayCitas()) {
        <section class="centro"><h2>Hoy no hay citas</h2><p>La agenda está cerrada este día.</p></section>
      } @else {
        <div class="columnas" [style.--n]="lista().length">
          @for (p of lista(); track $index) {
            <section class="caja">
              <h2>{{ p.nombre }}</h2>
              @for (c of p.citas; track c.inicio) {
                <article [class.ahora]="c.enCurso">
                  <p class="hora">{{ legible(c.inicio) }}
                    @if (c.enCurso) { <span class="chip verde">Ahora</span> } @else if (!c.confirmada) { <span class="chip ambar">Por confirmar</span> }</p>
                  <strong>{{ c.cliente }}</strong>
                  <span>{{ c.servicio }}</span>
                </article>
              } @empty { <p class="nada">{{ p.pasadas ? 'Ya no hay más citas hoy' : 'Sin citas hoy' }}</p> }
              @if (p.mas) { <p class="nada">y {{ p.mas }} más</p> }
              @if (p.pasadas) { <p class="pasadas">{{ p.pasadas }} {{ p.pasadas === 1 ? 'terminada' : 'terminadas' }}</p> }
            </section>
          }
        </div>
      }
    } @else {
      <section class="centro"><h1>Cargando la agenda…</h1><p>La primera vez puede tardar hasta un minuto.</p></section>
    }
  `,
  styles: [ESTILOS_TV, `
    .columnas { display: grid; gap: .9em; grid-template-columns: repeat(auto-fit, minmax(max(13em, calc((100% - (var(--n) - 1) * .9em) / var(--n))), 1fr)); align-items: start; }
    .columnas .caja { display: grid; gap: .6em; }
    .columnas h2 { margin: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    article { display: grid; gap: .1em; padding: .6em .8em; border-radius: .7em; background: #2c2420; border-left: .3em solid #5b4c43; }
    article.ahora { background: #173f2b; border-left-color: #4fc58a; }
    article strong { font-size: 1.25em; line-height: 1.2; }
    article span:not(.chip) { color: #cbbfb3; }
    article.ahora span:not(.chip) { color: #cdeedb; }
    .hora { display: flex; flex-wrap: wrap; align-items: center; justify-content: space-between; gap: .4em; margin: 0; font-size: 1.15em; font-weight: 700; font-variant-numeric: tabular-nums; }
    .hora .chip { font-size: .7em; }
    .nada, .pasadas { margin: 0; color: #a89a8e; }
  `],
})
export class AgendaTvPage {
  readonly token = input.required<string>();

  /** Cada minuto en horario; fuera de él, cada media hora para no mantener despierto el servidor. */
  protected readonly tv = pantallaTv<AgendaTv>(() => `agenda/${this.token()}`,
    (d) => (d.horario && dentroDeHorario(d.ahora, d.horario[0], d.horario[1]) ? 60 : 1800));
  protected readonly legible = horaLegible;
  protected readonly hora = computed(() => horaLegible(this.tv.ahora()));
  protected readonly dia = computed(() => diaLegible(this.tv.ahora()));
  protected readonly lista = computed(() => columnas(this.tv.datos()?.personas ?? [], this.tv.ahora()));
  protected readonly hayCitas = computed(() => !!this.tv.datos()?.personas.some((p) => p.citas.length));
}
