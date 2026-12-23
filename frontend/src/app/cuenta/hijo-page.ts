import { DatePipe } from '@angular/common';
import { Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { calificacionTexto, reprobada } from '../admin/escolar/academico.model';
import { pesos } from '../admin/escolar/escolar.model';
import { mensajeDeError } from '../admin/autorizacion';
import { AvisoEscolarFila } from '../escuela/aviso-escolar';
import { EscuelaClienteApi } from '../escuela/escuela.api';
import { periodosCortos, porcentajeAsistencia, totalElegido } from '../escuela/escuela.model';

/** Un hijo en el portal de padres: boleta del ciclo actual, asistencia, estado de cuenta y avisos. */
@Component({
  selector: 'app-hijo-page',
  imports: [RouterLink, DatePipe, AvisoEscolarFila],
  styleUrl: './cuenta.scss',
  styles: `
    .volver { font-size: .9rem; }
    .desplazable { overflow-x: auto; }
    table { width: 100%; border-collapse: collapse; font-size: .92rem; }
    th, td { padding: .4rem .45rem; border-bottom: 1px solid var(--linea); text-align: left; }
    th { font-weight: 600; color: var(--tinta-suave); font-size: .8rem; }
    td.n, th.n { text-align: right; font-variant-numeric: tabular-nums; white-space: nowrap; }
    .rojo { color: light-dark(#c0392b, #ff8a7c); font-weight: 700; }
    tfoot td { font-weight: 700; }
    .cifras { display: flex; flex-wrap: wrap; gap: 1.2rem; margin: 0 0 .5rem; }
    .cifras div { display: grid; }
    .cifras strong { font-family: var(--font-display); font-size: 1.7rem; line-height: 1.2; font-variant-numeric: tabular-nums; }
    .cifras small { color: var(--tinta-suave); }
    td small { display: block; font-size: .85em; }
    .al-corriente, .recibo { margin: 0 0 .6rem; padding: .7rem .95rem; border-radius: .8rem; background: color-mix(in srgb, var(--follaje) 13%, var(--superficie)); }
    .pagar .btn { width: 100%; justify-content: center; }
    .pagar { display: grid; gap: .35rem; justify-items: start; margin: .8rem 0; }
    .pagar small { color: var(--tinta-suave); }
    .oculto { position: absolute; width: 1px; height: 1px; overflow: hidden; clip: rect(0 0 0 0); }
    .avisos { list-style: none; margin: 0; padding: 0; display: grid; gap: .5rem; }
  `,
  template: `
    <section class="tarjeta-cuenta ancha">
      <p class="volver"><a routerLink="/cuenta/escuela">← Mi escuela</a></p>
      @if (portal.value(); as p) {
        <h1>{{ p.hijo.nombre }}</h1>
        <p class="intro">{{ p.hijo.escuela }}@if (p.hijo.grupo) { · {{ p.hijo.grupo }} }</p>

        @if (p.boleta; as b) {
          <h2>Calificaciones · ciclo {{ b.ciclo }}</h2>
          @if (b.materias.length) {
            <div class="desplazable">
              <table>
                <thead><tr><th>Materia</th>@for (per of cortos(b.periodos); track $index) { <th class="n" [title]="b.periodos[$index]">{{ per }}</th> }<th class="n">Prom.</th></tr></thead>
                <tbody>
                  @for (m of b.materias; track m.materia) {
                    <tr><td>{{ m.materia }}</td>
                      @for (c of m.calificaciones; track $index) { <td class="n" [class.rojo]="b.numerica && reprobada(c)">{{ texto(c) }}</td> }
                      <td class="n" [class.rojo]="b.numerica && reprobada(m.promedio)">{{ texto(m.promedio) }}</td></tr>
                  }
                </tbody>
                <tfoot><tr><td [attr.colspan]="b.periodos.length + 1">Promedio general</td><td class="n">{{ texto(b.promedioGeneral) }}</td></tr></tfoot>
              </table>
            </div>
          } @else {
            <p class="nota">La escuela todavía no registra materias o calificaciones de este ciclo.</p>
          }

          <h2>Asistencia</h2>
          <div class="cifras">
            <div><strong>{{ porcentaje(b.asistencia) ?? '—' }}@if (porcentaje(b.asistencia) !== null) {%}</strong><small>asistencia</small></div>
            <div><strong>{{ b.asistencia.faltas }}</strong><small>faltas</small></div>
            <div><strong>{{ b.asistencia.retardos }}</strong><small>retardos</small></div>
            <div><strong>{{ b.asistencia.justificadas }}</strong><small>justificadas</small></div>
          </div>
        } @else {
          <p class="nota">No está inscrito en el ciclo actual de la escuela, así que no hay boleta que mostrar.</p>
        }

        @if (p.cuenta; as c) {
          <h2>Estado de cuenta</h2>
          <div class="cifras">
            <div><strong>{{ pesos(c.saldo) }}</strong><small>saldo</small></div>
            <div><strong [class.rojo]="c.saldoVencido > 0">{{ pesos(c.saldoVencido) }}</strong><small>vencido</small></div>
            @if (c.beca; as beca) { <div><strong>{{ beca.porcentaje }}%</strong><small>beca {{ beca.ciclo }}</small></div> }
          </div>
          @if (pendientes(c.cargos).length) {
          <div class="desplazable">
            <table>
              <thead><tr>@if (p.pagoEnLinea) { <th><span class="oculto">Pagar</span></th> }<th>Concepto</th><th>Vence</th><th class="n">Saldo</th></tr></thead>
              <tbody>
                @for (g of pendientes(c.cargos); track g.id) {
                  <tr>
                    @if (p.pagoEnLinea) {
                      <td><input type="checkbox" [checked]="elegidos().has(g.id)" (change)="elegir(g.id, $any($event.target).checked)"
                                 [attr.aria-label]="'Pagar ' + g.descripcion" /></td>
                    }
                    <td>{{ g.descripcion }}@if (g.recargo > 0) { <small class="rojo">con recargo</small> }</td>
                    <td [class.rojo]="g.vencido">{{ g.vence | date: 'd MMM y' }}@if (g.vencido) { <small>vencido</small> }</td><td class="n">{{ pesos(g.saldo) }}</td></tr>
                }
              </tbody>
            </table>
          </div>
          } @else { <p class="al-corriente">Sin pagos pendientes. ¡Gracias!</p> }
          @if (p.pagoEnLinea && pendientes(c.cargos).length) {
            <div class="pagar">
              <button type="button" class="btn primario" [disabled]="ocupado() || !elegidos().size" (click)="pagar()">
                Pagar {{ pesos(total()) }} en línea</button>
              <small>Tarjeta, transferencia u OXXO con Mercado Pago. La escuela recibe el pago y te da tu recibo con folio.</small>
              @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
            </div>
          }
          @if (c.pagos.length) {
            <h2>Pagos recibidos</h2>
            @for (pg of c.pagos; track pg.id) {
              @if (pg.estado === 'APLICADO') {
                <p class="recibo">Recibo folio <strong>{{ pg.folio }}</strong> · {{ pesos(pg.monto) }} · {{ pg.fecha | date: 'd MMM y' }}@if (pg.forma === 'EN_LINEA') { · pagado en línea }</p>
              }
            }
          }
          <p class="nota">{{ p.pagoEnLinea ? 'Para aclarar un cargo' : 'Para pagar o aclarar un cargo' }}, comunícate con la escuela.</p>
        }

        <h2>Avisos</h2>
        <ul class="avisos">
          @for (a of p.avisos; track a.id) { <li><app-aviso-escolar-fila [aviso]="a" /></li> }
          @empty { <li class="nota">Por ahora no hay avisos para {{ p.hijo.nombre }}.</li> }
        </ul>
      } @else if (portal.error(); as e) {
        <p class="error" role="alert">{{ mensaje(e) }}</p>
      } @else {
        <p class="nota">Cargando…</p>
      }
    </section>
  `,
})
export class HijoPage {
  readonly alumno = input.required<string>();

  private readonly api = inject(EscuelaClienteApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly pesos = pesos;
  protected readonly cortos = periodosCortos;
  protected readonly texto = calificacionTexto;
  protected readonly reprobada = reprobada;
  protected readonly porcentaje = porcentajeAsistencia;

  protected readonly portal = rxResource({ params: () => +this.alumno(), stream: ({ params }) => this.api.hijo(params) });

  /** Lo que falta pagar, del que vence primero al último. */
  protected pendientes<T extends { estado: string; saldo: number; vence: string }>(cargos: T[]): T[] {
    return cargos.filter((g) => g.estado === 'PENDIENTE' && g.saldo > 0).sort((a, b) => a.vence.localeCompare(b.vence));
  }

  private readonly router = inject(Router);
  /** Cargos a pagar: de entrada, todos los pendientes. */
  protected readonly elegidos = linkedSignal<ReadonlySet<number>>(
    () => new Set(this.pendientes(this.portal.value()?.cuenta?.cargos ?? []).map((g) => g.id)),
  );
  protected readonly total = computed(() => totalElegido(this.pendientes(this.portal.value()?.cuenta?.cargos ?? []), this.elegidos()));
  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);

  protected elegir(id: number, si: boolean): void {
    const s = new Set(this.elegidos());
    if (si) s.add(id); else s.delete(id);
    this.elegidos.set(s);
  }

  protected pagar(): void {
    this.ocupado.set(true);
    this.error.set(null);
    this.api.pagar(+this.alumno(), [...this.elegidos()]).subscribe({
      next: ({ token }) => void this.router.navigate(['/pago', token]),
      error: (e: unknown) => {
        this.ocupado.set(false);
        this.error.set(mensajeDeError(e));
      },
    });
  }
}
