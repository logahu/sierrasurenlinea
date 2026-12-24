import { DatePipe } from '@angular/common';
import { Component, ViewEncapsulation, computed, inject, input } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { mensajeDeError } from '../autorizacion';
import { enlaceWhatsApp } from './cobranza-page';
import { EscolarApi } from './escolar.api';
import { Recibo, nombreForma, pesos, telefonoLegible, valorSiHay } from './escolar.model';

/** El recibo en texto, para mandarlo por WhatsApp al tutor que paga. */
export function textoRecibo(r: Recibo): string {
  const [a, m, d] = r.pago.fecha.split('-');
  const cancelado = r.pago.estado === 'CANCELADO';
  return [
    `*${r.escuela}*`,
    `Recibo de pago folio ${r.pago.folio}${cancelado ? ' (CANCELADO)' : ''}`,
    `Alumno: ${r.alumno}`,
    ...r.pago.aplicado.map((x) => `• ${x.descripcion}: ${pesos(x.monto)}`),
    `Total: ${pesos(r.pago.monto)} (${nombreForma(r.pago.forma).toLowerCase()})`,
    `Fecha: ${d}/${m}/${a}`,
    ...(cancelado ? [] : ['Gracias por su pago.']),
  ].join('\n');
}

/** Recibo de un pago, para imprimir, guardar como PDF o mandar por WhatsApp. Al imprimir solo sale la hoja. */
@Component({
  selector: 'app-recibo-page',
  imports: [RouterLink, DatePipe],
  encapsulation: ViewEncapsulation.None,
  template: `
    @if (recibo.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    } @else if (r(); as r) {
      <div class="recibo-barra">
        <a [routerLink]="cuentaDe(r)">← Cuenta de {{ r.alumno }}</a>
        <span>
          @if (whatsapp(); as url) { <a class="btn" [href]="url" target="_blank" rel="noopener">Mandar por WhatsApp</a> }
          <button type="button" class="btn primario" (click)="imprimir()">Imprimir o guardar PDF</button>
        </span>
      </div>
      @if (!r.telefono) { <p class="ayuda">Para mandarlo por WhatsApp, el alumno necesita un tutor que paga con teléfono.</p> }
      <article class="recibo-hoja" aria-label="Recibo de pago">
        <header>
          <div>
            <h1>{{ r.escuela }}</h1>
            <p>@if (r.rvoe) { RVOE {{ r.rvoe }} }@if (r.rvoe && r.cct) { · }@if (r.cct) { CCT {{ r.cct }} }</p>
            <p>{{ r.direccion }}@if (r.direccion && r.telefonoEscuela) { · }@if (r.telefonoEscuela) { Tel. {{ telefono(r.telefonoEscuela) }} }</p>
          </div>
          <div class="derecha"><strong>Recibo de pago</strong><p class="folio">Folio {{ r.pago.folio }}</p><p>{{ r.pago.fecha | date: "d 'de' MMMM 'de' y" }}</p></div>
        </header>
        @if (r.pago.estado === 'CANCELADO') { <p class="cancelado">Cancelado: {{ r.pago.motivoCancelacion }}</p> }
        <dl>
          <div><dt>Alumno</dt><dd>{{ r.alumno }}</dd></div>
          @if (r.grupo) { <div><dt>Grupo</dt><dd>{{ r.grupo }}</dd></div> }
          @if (r.tutor) { <div><dt>Tutor que paga</dt><dd>{{ r.tutor }}</dd></div> }
          <div><dt>Forma de pago</dt><dd>{{ forma(r.pago.forma) }}@if (r.pago.referencia) { <small>{{ r.pago.referencia }}</small> }</dd></div>
        </dl>
        <table>
          <thead><tr><th>Concepto</th><th class="n">Pagado</th></tr></thead>
          <tbody>
            @for (x of r.pago.aplicado; track x.cargoId) { <tr><td>{{ x.descripcion }}</td><td class="n">{{ pesos(x.monto) }}</td></tr> }
            @if (sinAplicar() > 0) { <tr><td>Sin aplicar a un cargo</td><td class="n">{{ pesos(sinAplicar()) }}</td></tr> }
          </tbody>
          <tfoot><tr><td>Total</td><td class="n">{{ pesos(r.pago.monto) }}</td></tr></tfoot>
        </table>
        <footer>
          <p>{{ r.cobro ? 'Recibió: ' + r.cobro : 'Pagado en línea por la familia' }}</p>
          <p class="nota">Comprobante interno de la escuela. No es una factura (CFDI).</p>
        </footer>
      </article>
    } @else {
      <p class="ayuda" role="status">Cargando…</p>
    }
  `,
  styles: [`
    .recibo-barra { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: .8rem; margin-bottom: 1rem; }
    .recibo-barra span { display: flex; flex-wrap: wrap; gap: .5rem; }
    .recibo-barra > a { color: var(--acento-texto); }
    .recibo-barra a.btn { text-decoration: none; }
    .recibo-hoja { background: #fff; color: #1d1d1b; max-width: 44rem; margin: 0 auto; padding: 1.8rem 2rem; border: 1px solid #ddd; border-radius: 6px; font-size: .95rem; }
    .recibo-hoja header { display: flex; flex-wrap: wrap; justify-content: space-between; gap: .8rem 1.5rem; border-bottom: 2px solid #1d1d1b; padding-bottom: .7rem; }
    .recibo-hoja header > div { flex: 1 1 14rem; }
    .recibo-hoja h1 { font-size: 1.35rem; margin: 0; color: #1d1d1b; }
    .recibo-hoja header p { margin: .15rem 0 0; color: #555; font-size: .85rem; }
    .recibo-hoja .derecha { flex-grow: 0; text-align: right; }
    .recibo-hoja header .folio { font-size: 1.2rem; font-weight: 700; color: #1d1d1b; }
    .recibo-hoja .cancelado { margin: 1rem 0 0; padding: .5rem .8rem; border: 2px solid #b02a37; color: #b02a37; font-weight: 700; }
    .recibo-hoja dl { display: grid; grid-template-columns: repeat(auto-fit, minmax(11rem, 1fr)); gap: .7rem 1.2rem; margin: 1rem 0; }
    .recibo-hoja dt { font-size: .8rem; color: #666; }
    .recibo-hoja dd { margin: 0; font-weight: 600; }
    .recibo-hoja dd small { display: block; font-weight: 400; color: #555; }
    .recibo-hoja table { width: 100%; border-collapse: collapse; }
    .recibo-hoja th, .recibo-hoja td { border-bottom: 1px solid #bbb; padding: .5rem .4rem; text-align: left; }
    .recibo-hoja th { font-size: .82rem; color: #555; }
    .recibo-hoja .n { text-align: right; font-variant-numeric: tabular-nums; white-space: nowrap; }
    .recibo-hoja tfoot td { font-weight: 700; font-size: 1.1rem; border-bottom: 0; }
    .recibo-hoja footer { margin-top: 1.4rem; }
    .recibo-hoja footer p { margin: 0; }
    .recibo-hoja .nota { margin-top: .4rem; font-size: .78rem; color: #666; }
    @media (max-width: 37.5rem) { .recibo-hoja { padding: 1.2rem 1.1rem; } .recibo-hoja .derecha { text-align: left; } }
    @media print {
      html, body { background: #fff !important; }
      body * { visibility: hidden !important; }
      .recibo-hoja, .recibo-hoja * { visibility: visible !important; }
      .recibo-hoja { position: absolute; left: 0; top: 0; width: 100%; max-width: none; border: 0; padding: 0; }
      @page { size: letter; margin: 1.5cm; }
    }
  `],
})
export class ReciboPage {
  readonly slug = input.required<string>();
  readonly pago = input.required<string>();
  /** Pantalla de caja (/admin/escuela/…). */
  readonly personal = input(false);

  private readonly api = inject(EscolarApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly pesos = pesos;
  protected readonly forma = nombreForma;
  protected readonly telefono = telefonoLegible;

  protected readonly recibo = rxResource({
    params: () => ({ slug: this.slug(), id: Number(this.pago()) }),
    stream: ({ params }) => this.api.recibo(params.slug, params.id),
  });
  protected readonly r = computed(() => valorSiHay(this.recibo));
  protected readonly whatsapp = computed(() => {
    const r = this.r();
    return r ? enlaceWhatsApp(r.telefono, textoRecibo(r)) : null;
  });
  /** Pago en línea que llegó cuando ya no había qué cubrir. */
  protected readonly sinAplicar = computed(() => {
    const p = this.r()?.pago;
    return p ? Math.round((p.monto - p.aplicado.reduce((s, x) => s + x.monto, 0)) * 100) / 100 : 0;
  });

  protected cuentaDe(r: Recibo): (string | number)[] {
    return this.personal() ? ['/admin/escuela', this.slug(), 'caja', r.alumnoId]
      : ['/admin/negocios', this.slug(), 'escolar', 'alumnos', r.alumnoId];
  }

  protected imprimir(): void {
    window.print();
  }
}
