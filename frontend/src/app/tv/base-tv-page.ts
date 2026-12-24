import { Component, computed, input } from '@angular/core';
import { ESTILOS_TV, diaLegible, pantallaTv } from './pantalla';
import { BaseTv, EstadoViajeTv, dentroDeHorario, estadoUnidad, horaLegible, lleva, viajesEnOrden } from './tv.model';

const ESTADO: Record<EstadoViajeTv, { texto: string; clase: string }> = {
  SOLICITADO: { texto: 'Espera chofer', clase: 'ambar' },
  ASIGNADO: { texto: 'Va por el pasajero', clase: 'azul' },
  LLEGO: { texto: 'Llegó por el pasajero', clase: 'azul' },
  A_BORDO: { texto: 'A bordo', clase: 'verde' },
};
/** Un viaje que lleva más de esto sin chofer se pinta de rojo. */
const URGE = 180;

/** El tablero de la base en la TV del sitio: viajes, rol de turnos, unidades y programados. Solo se mira. */
@Component({
  selector: 'app-base-tv-page',
  template: `
    @if (tv.cancelada(); as m) {
      <section class="centro"><h1>Pantalla cancelada</h1><p>{{ m }}</p></section>
    } @else if (tv.datos(); as d) {
      <header class="cabeza">
        <i [style.background]="d.color" aria-hidden="true">{{ d.sitio.charAt(0) }}</i>
        <div><h1>Base · {{ d.sitio }}</h1><p>{{ dia() }} · turno de {{ legible(d.turnoInicio) }} a {{ legible(d.turnoFin) }}</p></div>
        <span class="reloj">{{ hora().slice(0, -3) }}<small>{{ hora().slice(-2) }}</small></span>
      </header>
      @if (tv.sinConexion()) { <p class="sin" role="status">Sin conexión. Se muestra lo último que llegó; revisa el panel de la base.</p> }
      @let k = cuentas();
      <dl class="kpis">
        <div [class.atender]="k.esperan"><dt>Esperan chofer</dt><dd>{{ k.esperan }}</dd></div>
        <div><dt>Unidades libres</dt><dd>{{ k.libres }}</dd></div>
        <div><dt>En viaje u ocupadas</dt><dd>{{ k.enViaje }}</dd></div>
        <div><dt>Comida o permiso</dt><dd>{{ k.pausa }}</dd></div>
      </dl>
      <div class="tablero">
        <section class="caja viajes">
          <h2>Viajes</h2>
          @for (v of viajes(); track v.folio) {
            <article [class.espera]="v.estado === 'SOLICITADO'" [class.urge]="v.estado === 'SOLICITADO' && v.lleva > urge">
              <div class="ruta"><strong>{{ v.origen }}</strong><span>a {{ v.destino }}</span></div>
              <div class="quien">
                @if (v.unidad) { <b>Unidad {{ v.unidad }}</b> }
                @if (v.chofer) { <span>{{ v.chofer }}</span> } @else if (v.ofrecidoA) { <span>Se le ofrece a {{ v.ofrecidoA }}</span> }
              </div>
              <div class="estado"><span class="chip {{ estado[v.estado].clase }}">{{ estado[v.estado].texto }}</span><span>{{ tiempo(v.lleva) }}</span></div>
            </article>
          } @empty { <p class="nada">Sin viajes en este momento.</p> }
          @if (masViajes(); as n) { <p class="nada">y {{ n }} más en el panel</p> }
        </section>
        <div class="lado">
          @if (d.rol; as fila) {
            <section class="caja">
              <h2>Rol de turnos</h2>
              <ol class="rol">
                @for (l of fila.slice(0, 6); track l.lugar) {
                  <li [class.toca]="l.ofrecido"><b>{{ l.lugar }}</b><span>{{ l.chofer }}</span><em>{{ l.unidad ? 'Unidad ' + l.unidad : '' }}</em></li>
                } @empty { <li class="nada">Nadie en la fila.</li> }
              </ol>
            </section>
          }
          <section class="caja">
            <h2>Unidades</h2>
            <ul class="unidades">
              @for (u of d.unidades; track u.numero) {
                @let e = unidad(u);
                <li class="{{ e.clase }}"><b>{{ u.numero }}</b><span>{{ u.chofer ?? 'Sin chofer' }}</span><em>{{ e.texto }}</em></li>
              } @empty { <li class="nada">Sin unidades en servicio.</li> }
            </ul>
          </section>
          @if (d.programados.length) {
            <section class="caja">
              <h2>Programados</h2>
              <ul class="programados">
                @for (p of d.programados; track p.folio) {
                  <li><b>{{ p.hora.slice(0, 10) === d.ahora.slice(0, 10) ? '' : p.hora.slice(8, 10) + '/' + p.hora.slice(5, 7) + ' ' }}{{ legible(p.hora) }}</b>
                    <span>{{ p.origen }} a {{ p.destino }}</span><em>{{ p.chofer ?? 'Sin chofer' }}</em></li>
                }
              </ul>
            </section>
          }
        </div>
      </div>
    } @else {
      <section class="centro"><h1>Cargando la base…</h1><p>La primera vez puede tardar hasta un minuto.</p></section>
    }
  `,
  styles: [ESTILOS_TV, `
    .kpis { display: grid; grid-template-columns: repeat(4, 1fr); gap: .9em; margin: 0 0 .9em; }
    .kpis div { display: flex; align-items: baseline; justify-content: space-between; gap: .5em; padding: .4em 1em; border-radius: .8em; background: #211a17; border: 1px solid #3a302b; }
    .kpis dt { font-size: 1.1em; color: #cbbfb3; }
    .kpis dd { margin: 0; font: 700 2.4em/1.15 var(--font-display); color: #fff; font-variant-numeric: tabular-nums; }
    .kpis .atender { background: #6b4700; border-color: #e0a030; } .kpis .atender dt { color: #ffe2a8; }
    .tablero { display: grid; grid-template-columns: minmax(0, 1.7fr) minmax(0, 1fr); gap: .9em; align-items: start; }
    .lado { display: grid; gap: .9em; }
    .viajes article { display: grid; grid-template-columns: minmax(0, 1.5fr) minmax(0, 1fr) auto; gap: .2em 1em; align-items: center;
                      padding: .6em .8em; margin-bottom: .5em; border-radius: .7em; background: #2c2420; border-left: .3em solid #5b4c43; }
    .viajes article.espera { background: #4a3300; border-left-color: #ffb52e; }
    .viajes article.urge { background: #5c1a1a; border-left-color: #ff6b5e; }
    .ruta, .quien { display: grid; min-width: 0; } .ruta strong { font-size: 1.35em; line-height: 1.2; }
    .ruta span, .quien span { color: #d8ccc0; }
    .estado { display: grid; justify-items: end; gap: .2em; font-variant-numeric: tabular-nums; }
    ol, ul { list-style: none; margin: 0; padding: 0; }
    li { display: flex; align-items: center; gap: .6em; min-width: 0; }
    li span { flex: 1; min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    li em { font-style: normal; color: #cbbfb3; white-space: nowrap; }
    .rol li { padding: .3em .5em; border-radius: .5em; } .rol b { width: 1.3em; font-size: 1.2em; }
    .rol li.toca { background: #4a3300; } .rol li:first-child { font-size: 1.1em; font-weight: 700; }
    .unidades { display: grid; grid-template-columns: repeat(auto-fill, minmax(12em, 1fr)); gap: .4em; }
    .unidades li { padding: .3em .6em; border-radius: .5em; border-left: .3em solid #6d6058; background: #2c2420; }
    .unidades li.verde { border-color: #4fc58a; } .unidades li.azul { border-color: #5fa2f0; } .unidades li.ambar { border-color: #ffb52e; }
    .unidades li.gris { opacity: .65; }
    .programados li { padding: .25em 0; } .programados b { white-space: nowrap; }
    .nada { margin: 0; color: #a89a8e; }
    @media (max-width: 60rem) { .tablero { grid-template-columns: 1fr; } .kpis { grid-template-columns: repeat(2, 1fr); } }
    @media (max-width: 40rem) { .viajes article { grid-template-columns: 1fr; } .estado { justify-items: start; } }
  `],
})
export class BaseTvPage {
  readonly token = input.required<string>();

  /** Cada 15 s durante el turno o con viajes en curso; si no, cada media hora. */
  protected readonly tv = pantallaTv<BaseTv>(() => `taxis/${this.token()}`,
    (d) => (d.viajes.length || dentroDeHorario(d.ahora, d.turnoInicio, d.turnoFin) ? 15 : 1800));
  protected readonly estado = ESTADO;
  protected readonly urge = URGE;
  protected readonly unidad = estadoUnidad;
  protected readonly legible = horaLegible;
  protected readonly tiempo = lleva;
  protected readonly hora = computed(() => horaLegible(this.tv.ahora()));
  protected readonly dia = computed(() => diaLegible(this.tv.ahora()));
  private readonly todos = computed(() => viajesEnOrden(this.tv.datos()?.viajes ?? []));
  protected readonly viajes = computed(() => this.todos().slice(0, 8).map((v) => ({ ...v, lleva: v.segundos + this.tv.desdeDatos() })));
  protected readonly masViajes = computed(() => Math.max(0, this.todos().length - 8));
  protected readonly cuentas = computed(() => {
    const unidades = (this.tv.datos()?.unidades ?? []).map((u) => estadoUnidad(u).clase);
    return {
      esperan: this.todos().filter((v) => v.estado === 'SOLICITADO').length,
      libres: unidades.filter((c) => c === 'verde').length,
      enViaje: unidades.filter((c) => c === 'azul').length,
      pausa: unidades.filter((c) => c === 'ambar').length,
    };
  });
}
