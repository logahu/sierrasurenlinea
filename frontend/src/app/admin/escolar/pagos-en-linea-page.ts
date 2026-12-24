import { DatePipe } from '@angular/common';
import { Component, computed, inject, input } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { AdminApi } from '../admin.api';
import { mensajeDeError } from '../autorizacion';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { EscolarApi } from './escolar.api';
import { ESTILOS_ESCOLAR } from './escolar.estilos';
import { PagoEnLinea, hoyEnMexico, periodoDe, pesos, valorSiHay } from './escolar.model';

/** Lo que pagaron las familias desde el portal, para la dirección y para caja. Solo se consulta. */
@Component({
  selector: 'app-pagos-en-linea-page',
  imports: [NegocioTabs, RouterLink, DatePipe],
  template: `
    @if (!personal()) { <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="escolar-en-linea" /> }
    <header class="escolar-cabeza">
      <h2 class="subtitulo">Pagos en línea</h2>
      <p class="guia">Lo que pagan las familias desde el portal. El recibo se hace solo y se descuenta de su cuenta: no lo vuelvas a cobrar en caja.</p>
    </header>
    @if (pagos.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    } @else if (lista(); as lista) {
      <dl class="kpis">
        <div><dt>recibido este mes</dt><dd>{{ pesos(delMes().total) }}</dd></div>
        <div><dt>{{ delMes().pagos === 1 ? 'pago este mes' : 'pagos este mes' }}</dt><dd>{{ delMes().pagos }}</dd></div>
      </dl>
      <section class="ficha" aria-label="Lista de pagos en línea">
        @if (lista.length) {
          <table class="tabla-escolar apila">
            <thead><tr><th>Alumno</th><th>Recibido</th><th>Pagó</th><th class="num">Monto</th><th></th></tr></thead>
            <tbody>
              @for (p of lista; track p.pagoId) {
                <tr [class.cerrado]="p.reembolsado">
                  <td><a [routerLink]="cuentaDe(p.alumnoId)">{{ p.alumno }}</a>
                    @if (p.reembolsado) { <span class="chip-escolar alerta">Reembolsado</span> }
                    <small>Folio {{ p.folio }}</small></td>
                  <td data-l="Recibido">{{ p.recibido | date: 'd MMM y, h:mm a' }}</td>
                  <td data-l="Pagó">{{ p.tutor ?? 'Sin tutor' }}</td>
                  <td class="num" data-l="Monto"><strong>{{ pesos(p.monto) }}</strong>
                    @if (p.sinAplicar > 0 && !p.reembolsado) { <small class="rojo">{{ pesos(p.sinAplicar) }} sin aplicar</small> }</td>
                  <td class="num"><a class="btn" [routerLink]="reciboDe(p)" [attr.aria-label]="'Ver recibo folio ' + p.folio">Recibo</a></td>
                </tr>
              }
            </tbody>
          </table>
          @if (sinAplicar()) { <p class="ayuda">«Sin aplicar» es dinero recibido que no tenía cargo pendiente. {{ personal() ? 'Avisa a la dirección' : 'Devuélvelo en «Cobrar y pagos» o acuérdalo con la familia' }}.</p> }
        } @else {
          <p class="ayuda">Todavía no hay pagos en línea.</p>
        }
      </section>
    } @else {
      <p class="ayuda" role="status">Cargando…</p>
    }
  `,
  styles: [ESTILOS_ESCOLAR],
})
export class PagosEnLineaPage {
  readonly slug = input.required<string>();
  /** Pantalla de caja (/admin/escuela/…): sin el menú del negocio. */
  readonly personal = input(false);

  private readonly admin = inject(AdminApi);
  private readonly api = inject(EscolarApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly pesos = pesos;

  protected readonly negocio = rxResource({
    params: () => (this.personal() ? undefined : this.slug()),
    stream: ({ params }) => this.admin.negocio(params),
  });
  protected readonly pagos = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.pagosEnLinea(params) });
  protected readonly lista = computed(() => valorSiHay(this.pagos));
  protected readonly delMes = computed(() => {
    const mes = periodoDe(hoyEnMexico());
    const suyos = (this.lista() ?? []).filter((p) => !p.reembolsado && periodoDe(hoyEnMexico(new Date(p.recibido))) === mes);
    return { pagos: suyos.length, total: suyos.reduce((s, p) => s + p.monto, 0) };
  });
  protected readonly sinAplicar = computed(() => (this.lista() ?? []).some((p) => p.sinAplicar > 0 && !p.reembolsado));

  protected cuentaDe(alumno: number): (string | number)[] {
    return this.personal() ? ['/admin/escuela', this.slug(), 'caja', alumno] : ['/admin/negocios', this.slug(), 'escolar', 'alumnos', alumno];
  }

  protected reciboDe(p: PagoEnLinea): (string | number)[] {
    return [...this.cuentaDe(p.alumnoId), 'recibos', p.pagoId];
  }
}
