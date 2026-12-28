import { CurrencyPipe, DecimalPipe } from '@angular/common';
import { Component, computed, inject, input, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { mensajeDeError } from '../autorizacion';
import { CuentaTablero, TaxisApi } from './taxis.api';

/** «12 de 40 (30 %)»: qué parte del total es. */
export function parte(n: number, total: number): string {
  return total ? `${n} de ${total} (${Math.round((n / total) * 100)} %)` : '0';
}

/** Barras de un día o de las horas: alto relativo al mayor, en %. Con todo en cero, todas en cero. */
export function barras(cuentas: CuentaTablero[]): { clave: string; viajes: number; alto: number }[] {
  const max = Math.max(0, ...cuentas.map((c) => c.viajes));
  return cuentas.map((c) => ({ ...c, alto: max ? Math.round((c.viajes / max) * 100) : 0 }));
}

/** Horas con viajes, recortadas a la primera y la última con pedidos (al menos de 6 a 22). */
export function horasVisibles(cuentas: CuentaTablero[]): CuentaTablero[] {
  const con = cuentas.map((c, i) => (c.viajes ? i : -1)).filter((i) => i >= 0);
  const desde = Math.min(6, ...con);
  const hasta = Math.max(22, ...con);
  return cuentas.slice(desde, hasta + 1);
}

/** «28 dic» para las barras de los días. */
export function diaCorto(fecha: string): string {
  const [a, m, d] = fecha.split('-').map(Number);
  return new Date(a, m - 1, d).toLocaleDateString('es-MX', { day: 'numeric', month: 'short' }).replace('.', '');
}

/**
 * Tablero del presidente: cómo va el sitio hoy, en 7 o en 30 días. Viajes, cobros, esperas, horas
 * pico, choferes, colonias y calificaciones. La base no lo ve.
 */
@Component({
  selector: 'app-tablero-sitio',
  imports: [CurrencyPipe, DecimalPipe],
  template: `
    <section class="ficha tablero">
      <div class="cab">
        <h2>Tablero del sitio</h2>
        <div class="periodo" role="group" aria-label="Periodo">
          @for (p of periodos; track p[0]) {
            <button type="button" [class.on]="dias() === p[0]" [attr.aria-pressed]="dias() === p[0]" (click)="dias.set(p[0])">{{ p[1] }}</button>
          }
        </div>
      </div>
      @if (datos.value(); as t) {
        <p class="ayuda">Viajes pedidos {{ t.dias === 1 ? 'hoy' : 'del ' + diaCorto(t.desde) + ' al ' + diaCorto(t.hasta) }}.
          Los montos son los que capturan los choferes al terminar.
          @if (t.deprueba) {
            <label class="pruebas"><input type="checkbox" [checked]="t.conPruebas" (change)="pruebas.set($any($event.target).checked)" />
              Incluir {{ t.deprueba }} {{ t.deprueba === 1 ? 'viaje' : 'viajes' }} de prueba</label>
          }
        </p>
        @let tot = t.totales;
        <div class="kpis">
          <div class="kpi"><span>Viajes pedidos</span><b>{{ tot.pedidos }}</b>
            <small>{{ tot.programados }} programados · {{ tot.sinCuenta }} sin cuenta</small></div>
          <div class="kpi"><span>Terminados</span><b>{{ tot.terminados }}</b><small>{{ parte(tot.terminados, tot.pedidos) }}</small></div>
          <div class="kpi"><span>Cancelados</span><b>{{ tot.cancelados }}</b>
            <small>pasajero {{ tot.canceladosPasajero }} · chofer {{ tot.canceladosChofer }} · base {{ tot.canceladosBase }}</small></div>
          <div class="kpi"><span>Cobrado</span><b>{{ tot.cobrado | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }}</b>
            <small>@if (tot.ticketPromedio != null) { {{ tot.ticketPromedio | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }} por viaje } @else { sin cobros }</small></div>
          <div class="kpi"><span>Espera para tener chofer</span><b>{{ tot.esperaMin != null ? (tot.esperaMin | number: '1.0-1') + ' min' : '—' }}</b>
            <small>de que pide a que lo toman</small></div>
          <div class="kpi"><span>Llegada al punto</span><b>{{ tot.llegadaMin != null ? (tot.llegadaMin | number: '1.0-1') + ' min' : '—' }}</b>
            <small>de que lo toman a que llega</small></div>
          <div class="kpi"><span>Calificación</span><b>{{ t.calidad.estrellas != null ? '★ ' + (t.calidad.estrellas | number: '1.1-1') : '—' }}</b>
            <small>{{ t.calidad.calificaciones }} {{ t.calidad.calificaciones === 1 ? 'calificación' : 'calificaciones' }}</small></div>
          <div class="kpi" [class.alerta]="tot.alertasSos"><span>Alertas SOS</span><b>{{ tot.alertasSos }}</b>
            <small>en viajes del periodo</small></div>
          <div class="kpi" [class.alerta]="t.calidad.quejasAbiertas"><span>Quejas sin resolver</span><b>{{ t.calidad.quejasAbiertas }}</b>
            <small>de cualquier fecha</small></div>
        </div>

        <div class="dos">
          <div class="grafica">
            <h3>Viajes por hora</h3>
            <div class="barras" role="list" aria-label="Viajes por hora del día">
              @for (b of porHora(); track b.clave) {
                <div class="col" role="listitem" [attr.aria-label]="b.clave + ':00, ' + b.viajes + ' viajes'" [title]="b.clave + ':00 · ' + b.viajes + ' viajes'">
                  <i [style.height.%]="b.alto" [class.cero]="!b.viajes"></i><span>{{ b.clave }}</span>
                </div>
              }
            </div>
            @if (horaPico(); as h) { <p class="ayuda">Hora con más pedidos: <b>{{ h.clave }}:00</b> ({{ h.viajes }}).</p> }
          </div>
          @if (t.dias > 1) {
            <div class="grafica">
              <h3>Viajes por día</h3>
              <div class="barras" [class.densa]="t.dias > 7" role="list" aria-label="Viajes por día">
                @for (b of porDia(); track b.clave; let i = $index) {
                  <div class="col" role="listitem" [attr.aria-label]="diaCorto(b.clave) + ', ' + b.viajes + ' viajes'" [title]="diaCorto(b.clave) + ' · ' + b.viajes + ' viajes'">
                    <i [style.height.%]="b.alto" [class.cero]="!b.viajes"></i><span>{{ t.dias <= 7 || i % 5 === 0 ? diaCorto(b.clave) : '' }}</span>
                  </div>
                }
              </div>
            </div>
          }
        </div>

        <h3>Choferes</h3>
        @if (t.choferes.length) {
          <div class="tabla"><table>
            <thead><tr><th>Chofer</th><th class="num">Viajes</th><th class="num">Cobrado</th><th class="num">Calificación</th></tr></thead>
            <tbody>
              @for (c of t.choferes; track c.id) {
                <tr><td>{{ c.nombre }}</td><td class="num">{{ c.viajes }}</td>
                  <td class="num">{{ c.cobrado | currency: 'MXN' : 'symbol-narrow' : '1.0-0' }}</td>
                  <td class="num">@if (c.estrellas != null) { ★ {{ c.estrellas | number: '1.1-1' }} <small>({{ c.calificaciones }})</small> } @else { — }</td></tr>
              }
            </tbody>
          </table></div>
        } @else {
          <p class="ayuda">Todavía no hay viajes terminados en este periodo.</p>
        }

        <div class="dos">
          @for (lista of [['¿De dónde piden?', t.origenes], ['¿A dónde van?', t.destinos]]; track $index) {
            <div>
              <h3>{{ lista[0] }}</h3>
              @let filas = $any(lista[1]);
              @if (filas.length) {
                <ul class="colonias">
                  @for (c of barras(filas); track c.clave) {
                    <li><span>{{ c.clave }}</span><span class="b"><i [style.width.%]="c.alto"></i></span><b>{{ c.viajes }}</b></li>
                  }
                </ul>
              } @else { <p class="ayuda">Sin viajes.</p> }
            </div>
          }
        </div>
      } @else if (datos.error(); as e) {
        <p class="error" role="alert">{{ mensaje(e) }}</p>
      } @else {
        <p class="ayuda" role="status">Cargando tablero…</p>
      }
    </section>
  `,
  styles: `
    .tablero .cab { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: .6rem; }
    .periodo { display: inline-flex; border: 1px solid var(--linea); border-radius: 999px; overflow: hidden; }
    .periodo button { border: 0; background: transparent; padding: .35rem .9rem; cursor: pointer; color: var(--tinta-suave); font: inherit; }
    .periodo button.on { background: var(--follaje); color: #fff; font-weight: 600; }
    .pruebas { display: inline-flex; gap: .35rem; align-items: center; margin-left: .4rem; }
    .kpis { display: grid; grid-template-columns: repeat(auto-fill, minmax(11rem, 1fr)); gap: .7rem; margin: .8rem 0 1.2rem; }
    .kpi { border: 1px solid var(--linea); border-radius: var(--panel-radio, .9rem); padding: .7rem .85rem; display: grid; gap: .15rem; background: var(--superficie); }
    .kpi span { font-size: .82rem; color: var(--tinta-suave); }
    .kpi b { font-size: 1.55rem; color: var(--tinta); font-variant-numeric: tabular-nums; }
    .kpi small { color: var(--tinta-suave); font-size: .8rem; }
    .kpi.alerta { border-color: #e8590c; }
    .dos { display: grid; grid-template-columns: repeat(auto-fit, minmax(18rem, 1fr)); gap: 1.2rem; margin-bottom: 1rem; }
    h3 { margin: .4rem 0 .5rem; font-size: 1rem; }
    .barras { display: flex; align-items: flex-end; gap: 2px; height: 9rem; border-bottom: 1px solid var(--linea); padding-top: .4rem; }
    .barras .col { flex: 1; display: flex; flex-direction: column; justify-content: flex-end; align-items: center; height: 100%; min-width: 0; }
    .barras i { display: block; width: 100%; max-width: 1.6rem; background: var(--follaje); border-radius: 4px 4px 0 0; min-height: 2px; }
    .barras i.cero { background: var(--linea); }
    .barras span { font-size: .68rem; color: var(--tinta-suave); margin-top: .2rem; height: 1rem; white-space: nowrap; }
    .barras.densa span { font-size: .62rem; }
    .barras .col:hover i { filter: brightness(1.15); }
    .tabla { overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; font-size: .92rem; }
    th, td { text-align: left; padding: .45rem .5rem; border-bottom: 1px solid var(--linea); }
    th { color: var(--tinta-suave); font-weight: 600; font-size: .82rem; }
    .num { text-align: right; font-variant-numeric: tabular-nums; }
    .colonias { list-style: none; margin: 0; padding: 0; display: grid; gap: .35rem; }
    .colonias li { display: grid; grid-template-columns: minmax(6rem, 10rem) 1fr 2.2rem; align-items: center; gap: .5rem; font-size: .9rem; }
    .colonias .b { background: var(--fondo-alt); border-radius: 4px; height: .7rem; overflow: hidden; }
    .colonias .b i { display: block; height: 100%; background: var(--follaje); border-radius: 4px; }
    .colonias b { text-align: right; font-variant-numeric: tabular-nums; }
  `,
})
export class TableroSitioView {
  readonly slug = input.required<string>();
  private readonly api = inject(TaxisApi);
  protected readonly periodos: [1 | 7 | 30, string][] = [[1, 'Hoy'], [7, '7 días'], [30, '30 días']];
  protected readonly dias = signal<1 | 7 | 30>(1);
  protected readonly pruebas = signal(false);
  protected readonly datos = rxResource({
    params: () => ({ slug: this.slug(), dias: this.dias(), pruebas: this.pruebas() }),
    stream: ({ params }) => this.api.tablero(params.slug, params.dias, params.pruebas),
  });
  protected readonly porHora = computed(() => barras(horasVisibles(this.datos.value()?.porHora ?? [])));
  protected readonly porDia = computed(() => barras(this.datos.value()?.porDia ?? []));
  protected readonly horaPico = computed(() => {
    const h = this.datos.value()?.porHora ?? [];
    const max = h.reduce<CuentaTablero | null>((a, c) => (c.viajes && (!a || c.viajes > a.viajes) ? c : a), null);
    return max;
  });
  protected readonly parte = parte;
  protected readonly barras = barras;
  protected readonly diaCorto = diaCorto;
  protected readonly mensaje = mensajeDeError;
}

