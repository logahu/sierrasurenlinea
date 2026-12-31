import { CurrencyPipe } from '@angular/common';
import { Component, computed, inject, input, linkedSignal, output, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Avatar } from '../compartido/avatar';
import { CalificarViaje } from './calificar-viaje';
import { PaginaViajes, ViajePasado, ViajesApi, cuandoTexto, textoCancelacion } from './viaje';

/**
 * «Mis viajes» del pasajero con un sitio: los terminados y cancelados, con el chofer, el taxi y lo que costó.
 * Desde aquí repite la ruta, califica (hasta 7 días después) o pone una queja de ese viaje.
 */
@Component({
  selector: 'app-mis-viajes',
  imports: [CurrencyPipe, Avatar, CalificarViaje],
  template: `
    <section class="hoja" aria-labelledby="t-mis-viajes">
      <div class="cab"><h3 id="t-mis-viajes" tabindex="-1">Mis viajes</h3>@if (total()) { <span>{{ total() }} en total</span> }</div>
      <ul aria-live="polite">
        @for (v of lista(); track v.id) {
          <li>
            <button type="button" class="viaje" (click)="abierto.set(abierto() === v.id ? null : v.id)" [attr.aria-expanded]="abierto() === v.id">
              <span class="ruta"><strong>{{ v.origen }} → {{ v.destino }}</strong><small>{{ cuando(v.fecha) }}</small></span>
              <span class="lado">
                @if (v.estado === 'CANCELADO') { <em>Cancelado</em> }
                @else if (v.costo != null) { <b>{{ v.costo | currency: 'MXN' : 'symbol-narrow' : '1.0-2' }}</b> }
                @if (v.calificacion; as c) { <small><span aria-hidden="true">★ {{ c }}</span><span class="oculto">Calificado con {{ c }} de 5</span></small> }
                @else if (v.puedeCalificar) { <small class="falta">Sin calificar</small> }
              </span>
            </button>
            @if (abierto() === v.id) {
              <div class="detalle">
                @if (v.chofer; as c) {
                  <div class="chofer">
                    <app-avatar class="foto" [avatar]="c.avatar" [nombre]="c.nombre" />
                    <div><strong>{{ c.nombre }}</strong><small>{{ taxi(v) }}</small></div>
                  </div>
                }
                @if (v.origenReferencia) { <p><b>Te recogimos:</b> {{ v.origenReferencia }}</p> }
                @if (v.destinoReferencia) { <p><b>Destino:</b> {{ v.destinoReferencia }}</p> }
                @if (v.estado === 'CANCELADO') { <p>{{ cancelacion(v) }}</p> }
                <small>Folio {{ v.folio }} · {{ v.pasajeros }} {{ v.pasajeros === 1 ? 'pasajero' : 'pasajeros' }}@if (v.aproximado) { · precio aproximado }</small>
                @if (v.puedeCalificar) { <app-calificar-viaje [viaje]="v" (hecho)="calificado(v, $event.calificacion ?? null)" /> }
                <div class="acciones">
                  <button type="button" class="primario" (click)="repetir.emit(v)">Pedir otra vez</button>
                  <button type="button" (click)="queja.emit(v)">Poner una queja</button>
                </div>
              </div>
            }
          </li>
        } @empty {
          @if (consulta.error()) {
            <li class="nota" role="alert">No pudimos cargar tus viajes. <button type="button" (click)="consulta.reload()">Reintentar</button></li>
          } @else {
            <li class="nota">{{ consulta.isLoading() ? 'Cargando tus viajes…' : 'Aquí verás tus viajes con ' + sitio() + ' cuando terminen.' }}</li>
          }
        }
      </ul>
      @if (lista().length && consulta.error()) { <p class="nota" role="alert">No pudimos cargar más. <button type="button" (click)="consulta.reload()">Reintentar</button></p> }
      @else if (lista().length < total()) {
        <button type="button" class="mas" (click)="pagina.set(pagina() + 1)" [disabled]="consulta.isLoading()">
          {{ consulta.isLoading() ? 'Cargando…' : 'Ver más (' + (total() - lista().length) + ')' }}</button>
      }
    </section>
  `,
  styles: `
    .hoja { display: grid; gap: .75rem; padding: 1.15rem; background: var(--superficie); border: 1px solid var(--linea); border-radius: 1.1rem; min-width: 0; }
    .cab { display: flex; justify-content: space-between; align-items: baseline; gap: .5rem; } .cab span { color: var(--tinta-suave); font-size: .9rem; font-weight: 600; }
    h3 { margin: 0; font-family: var(--font-display); font-size: 1.2rem; scroll-margin-top: 8.5rem; outline: none; }
    p { margin: 0; line-height: 1.45; overflow-wrap: anywhere; } small { color: var(--tinta-suave); line-height: 1.4; }
    ul { list-style: none; margin: 0; padding: 0; display: grid; gap: .5rem; }
    li:not(.nota) { border: 1px solid var(--linea); border-radius: .8rem; min-width: 0; }
    button { font: inherit; color: inherit; cursor: pointer; }
    button:focus-visible { outline: 3px solid var(--acento-texto); outline-offset: 1px; }
    .viaje { width: 100%; display: flex; justify-content: space-between; align-items: center; gap: .75rem; padding: .75rem .9rem; border: 0; border-radius: .8rem; background: none; text-align: left; }
    .viaje:hover { background: var(--fondo-alt); }
    .ruta { display: grid; gap: .1rem; min-width: 0; overflow-wrap: anywhere; }
    .lado { flex: none; display: grid; justify-items: end; gap: .1rem; } .lado b { font-family: var(--font-display); font-size: 1.15rem; }
    .lado em { font-style: normal; font-size: .85rem; font-weight: 700; color: #b02525; } .lado .falta { font-weight: 700; color: var(--acento-texto); }
    @media (prefers-color-scheme: dark) { .lado em { color: #ff9c9c; } }
    .detalle { display: grid; gap: .7rem; padding: .8rem .9rem .9rem; border-top: 1px dashed var(--linea); }
    .chofer { display: flex; align-items: center; gap: .7rem; } .chofer div { display: grid; min-width: 0; }
    .foto { flex: none; width: 2.75rem; height: 2.75rem; border-radius: 50%; overflow: hidden; }
    .acciones { display: flex; flex-wrap: wrap; gap: .5rem; }
    .acciones button, .mas, .nota button { font-weight: 700; padding: .65rem 1.1rem; border-radius: 999px; border: 1px solid var(--linea); background: var(--superficie); }
    .acciones .primario { background: var(--acento); border-color: var(--acento); color: #fff; }
    .mas { justify-self: start; } button:disabled { opacity: .6; }
    .nota { color: var(--tinta-suave); font-size: .92rem; }
    .oculto { position: absolute; width: 1px; height: 1px; overflow: hidden; clip-path: inset(50%); white-space: nowrap; }
  `,
})
export class MisViajes {
  readonly slug = input.required<string>();
  readonly sitio = input.required<string>();
  /** Pedir otra vez la misma ruta. */
  readonly repetir = output<ViajePasado>();
  readonly queja = output<ViajePasado>();
  readonly hecho = output<number>();

  private readonly api = inject(ViajesApi);
  protected readonly cuando = cuandoTexto;
  protected readonly cancelacion = textoCancelacion;
  protected readonly abierto = signal<number | null>(null);
  protected readonly pagina = linkedSignal({ source: this.slug, computation: () => 0 });
  protected readonly consulta = rxResource({
    params: () => ({ slug: this.slug(), pagina: this.pagina() }),
    stream: ({ params }) => this.api.pasados(params.slug, params.pagina),
  });
  private readonly datos = computed(() => (this.consulta.hasValue() ? this.consulta.value() : undefined));
  /** Las páginas ya cargadas; mientras llega la siguiente se conserva lo que había. */
  protected readonly lista = linkedSignal<PaginaViajes | undefined, ViajePasado[]>({
    source: this.datos,
    computation: (d, previo) => {
      const antes = previo?.value ?? [];
      if (!d) return antes;
      if (d.pagina === 0) return d.viajes;
      const vistos = new Set(antes.map((v) => v.id));
      return [...antes, ...d.viajes.filter((v) => !vistos.has(v.id))];
    },
  });
  protected readonly total = linkedSignal<number | undefined, number>({ source: () => this.datos()?.total, computation: (t, previo) => t ?? previo?.value ?? 0 });

  protected taxi(v: ViajePasado): string {
    const t = v.taxi;
    return t ? ['Unidad ' + t.numero, t.placas, t.modelo, t.color].filter(Boolean).join(' · ') : '';
  }

  protected calificado(v: ViajePasado, estrellas: number | null): void {
    this.marcar(v.id, estrellas);
    this.hecho.emit(v.id);
  }

  /** También cuando se califica desde la tarjeta «Califica tu último viaje». */
  marcar(id: number, calificacion: number | null): void {
    this.lista.update((l) => l.map((x) => (x.id === id ? { ...x, calificacion, puedeCalificar: false } : x)));
  }
}
