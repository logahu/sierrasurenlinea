import { Component, computed, inject, input } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { EscolarApi } from './escolar.api';
import { ESTILOS_ESCOLAR } from './escolar.estilos';
import { pesos, valorSiHay } from './escolar.model';
import { resumenLecturas } from './portal.model';

/**
 * Lo primero que ve la dirección al entrar: cuántos alumnos hay, cuánto se debe, cuánto se ha cobrado
 * en el mes, cuántas familias usan el portal, quién debe más y si leyeron el último aviso.
 */
@Component({
  selector: 'app-resumen-escolar',
  imports: [RouterLink],
  template: `
    @if (r(); as r) {
      <dl class="kpis">
        <div><dt>{{ r.alumnos === 1 ? 'alumno inscrito' : 'alumnos inscritos' }} en {{ r.grupos }} {{ r.grupos === 1 ? 'grupo' : 'grupos' }}</dt><dd>{{ r.alumnos }}</dd></div>
        <div [class.mal]="r.vencido > 0"><dt>vencido{{ r.alumnosConAdeudo ? ', de ' + r.alumnosConAdeudo + (r.alumnosConAdeudo === 1 ? ' alumno' : ' alumnos') : '' }}</dt><dd>{{ pesos(r.vencido) }}</dd></div>
        <div class="bien"><dt>cobrado este mes</dt><dd>{{ pesos(r.cobradoMes) }}</dd></div>
        <div><dt>{{ r.familias === 1 ? 'familia usa' : 'familias usan' }} el portal</dt><dd>{{ r.familiasConPortal }} de {{ r.familias }}</dd></div>
      </dl>
    }
    <div class="dos">
      <section class="ficha" aria-labelledby="t-altos">
        <h3 id="t-altos">Adeudos más altos</h3>
        @if (mayores(); as lista) {
          @if (lista.length) {
            <table class="tabla-escolar"><tbody>
              @for (a of lista; track a.alumnoId) {
                <tr><td><a [routerLink]="[base(), 'alumnos', a.alumnoId]">{{ a.alumno }}</a><small>{{ a.grupo ?? 'Sin grupo' }}</small></td>
                  <td class="num rojo"><strong>{{ pesos(a.saldoVencido) }}</strong></td></tr>
              }
            </tbody></table>
            <p><a class="btn" [routerLink]="[base(), 'cobranza']">Ver la cobranza</a></p>
          } @else { <p class="ayuda">Nadie debe nada vencido.</p> }
        } @else { <p class="ayuda">{{ adeudos.error() ? 'No se pudieron cargar los adeudos.' : 'Cargando…' }}</p> }
      </section>
      <section class="ficha" aria-labelledby="t-ultimo">
        @if (ultimo(); as c) {
          <h3 id="t-ultimo">Último aviso: {{ c.titulo }}</h3>
          <p>{{ lecturas(c) }}</p>
          @if (c.conAcceso) { <span class="barra-avance" aria-hidden="true"><span [style.width.%]="100 * c.leidas / c.conAcceso"></span></span> }
          <p><a class="btn" [routerLink]="[base(), 'circulares']">Ver quién falta</a></p>
        } @else {
          <h3 id="t-ultimo">Avisos a las familias</h3>
          <p class="ayuda">Todavía no hay circulares.</p>
          <p><a class="btn" [routerLink]="[base(), 'circulares']">Escribir un aviso</a></p>
        }
      </section>
    </div>
  `,
  styles: [ESTILOS_ESCOLAR, ':host { display: block; }'],
})
export class ResumenEscolar {
  readonly slug = input.required<string>();
  private readonly api = inject(EscolarApi);
  protected readonly pesos = pesos;
  protected readonly lecturas = resumenLecturas;
  protected readonly base = computed(() => `/admin/negocios/${this.slug()}/escolar`);

  private readonly resumen = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.resumen(params) });
  protected readonly adeudos = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.adeudos(params) });
  private readonly circulares = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.circulares(params) });

  protected readonly r = computed(() => valorSiHay(this.resumen));
  protected readonly mayores = computed(() => valorSiHay(this.adeudos)?.slice(0, 5));
  protected readonly ultimo = computed(() => valorSiHay(this.circulares)?.find((c) => !c.retirada));
}
