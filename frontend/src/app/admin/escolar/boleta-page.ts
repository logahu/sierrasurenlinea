import { Component, ViewEncapsulation, computed, inject, input } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { mensajeDeError } from '../autorizacion';
import { calificacionTexto, reprobada } from './academico.model';
import { EscolarApi } from './escolar.api';

/**
 * Boleta del alumno en el ciclo actual, lista para imprimir o guardar como PDF desde el navegador
 * (al imprimir solo sale la hoja, sin el panel).
 */
@Component({
  selector: 'app-boleta-page',
  imports: [RouterLink],
  encapsulation: ViewEncapsulation.None,
  template: `
    <div class="boleta-barra">
      <a [routerLink]="['/admin/negocios', slug(), 'escolar', 'alumnos', alumno()]">← Expediente</a>
      <button type="button" class="btn primario" (click)="imprimir()" [disabled]="!boleta.hasValue()">Imprimir o guardar PDF</button>
    </div>
    @if (boleta.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    } @else if (b(); as b) {
      <article class="boleta-hoja" aria-label="Boleta de calificaciones">
        <header>
          <div>
            <h1>{{ b.escuela }}</h1>
            <p>{{ b.nivel }}@if (b.rvoe) { · RVOE {{ b.rvoe }} }@if (b.cct) { · CCT {{ b.cct }} }</p>
          </div>
          <div class="derecha"><strong>Boleta de calificaciones</strong><p>Ciclo escolar {{ b.ciclo }}</p></div>
        </header>
        <dl class="datos">
          <div><dt>Alumno</dt><dd>{{ b.alumno }}</dd></div>
          <div><dt>CURP</dt><dd>{{ b.curp }}</dd></div>
          <div><dt>Grupo</dt><dd>{{ b.grupo }}</dd></div>
        </dl>
        @if (b.numerica) {
          <table>
            <thead><tr><th>Materia</th>@for (p of b.periodos; track p) { <th class="n">{{ p }}</th> }<th class="n">Promedio</th></tr></thead>
            <tbody>
              @for (m of b.materias; track m.materia) {
                <tr>
                  <td>{{ m.materia }}</td>
                  @for (c of m.calificaciones; track $index) { <td class="n" [class.rojo]="reprobada(c)">{{ texto(c) }}</td> }
                  <td class="n fuerte" [class.rojo]="reprobada(m.promedio)">{{ texto(m.promedio) }}</td>
                </tr>
              }
            </tbody>
            <tfoot><tr><td [attr.colspan]="b.periodos.length + 1">Promedio general</td><td class="n fuerte">{{ texto(b.promedioGeneral) }}</td></tr></tfoot>
          </table>
        } @else {
          @for (m of b.materias; track m.materia) {
            <section class="campo">
              <h2>{{ m.materia }}</h2>
              @for (o of m.observaciones; track $index) { @if (o) { <p><strong>{{ b.periodos[$index] }}:</strong> {{ o }}</p> } }
              @if (!m.observaciones.length) { <p class="suave">Sin observaciones.</p> }
            </section>
          }
        }
        @if (conObservaciones().length) {
          <section class="campo">
            <h2>Observaciones</h2>
            @for (o of conObservaciones(); track $index) { <p>{{ o }}</p> }
          </section>
        }
        <p class="asistencia">Asistencias {{ b.asistencia.asistencias }} · Faltas {{ b.asistencia.faltas }}
          · Retardos {{ b.asistencia.retardos }} · Faltas justificadas {{ b.asistencia.justificadas }}</p>
        <footer>
          <div><span></span>Director(a)</div>
          <div><span></span>Madre, padre o tutor</div>
        </footer>
        <p class="nota">Boleta interna de la escuela; no sustituye la boleta oficial de la SEP. Calificaciones de 5 a 10; los promedios se truncan a un decimal.</p>
      </article>
    } @else {
      <p class="ayuda" role="status">Cargando…</p>
    }
  `,
  styles: [`
    .boleta-barra { display: flex; justify-content: space-between; align-items: center; gap: 1rem; margin-bottom: 1rem; }
    .boleta-hoja { background: #fff; color: #1d1d1b; max-width: 52rem; margin: 0 auto; padding: 2rem 2.2rem; border: 1px solid #ddd;
                   border-radius: 6px; font-size: .95rem; }
    .boleta-hoja header { display: flex; justify-content: space-between; gap: 1rem; border-bottom: 2px solid #1d1d1b; padding-bottom: .6rem; }
    .boleta-hoja h1 { font-size: 1.35rem; margin: 0; }
    .boleta-hoja header p { margin: .15rem 0 0; color: #555; font-size: .85rem; }
    .boleta-hoja .derecha { text-align: right; }
    .boleta-hoja .datos { display: grid; grid-template-columns: 2fr 1.4fr 1fr; gap: .6rem; margin: 1rem 0; }
    .boleta-hoja dt { font-size: .72rem; text-transform: uppercase; letter-spacing: .04em; color: #666; }
    .boleta-hoja dd { margin: 0; font-weight: 600; }
    .boleta-hoja table { width: 100%; border-collapse: collapse; }
    .boleta-hoja th, .boleta-hoja td { border: 1px solid #bbb; padding: .4rem .5rem; text-align: left; }
    .boleta-hoja th { background: #f1f1ee; font-size: .8rem; }
    .boleta-hoja .n { text-align: center; width: 6.5rem; font-variant-numeric: tabular-nums; }
    .boleta-hoja .fuerte { font-weight: 700; }
    .boleta-hoja tfoot td { font-weight: 700; background: #f7f7f4; }
    .boleta-hoja .rojo { color: #b02a37; }
    .boleta-hoja .campo h2 { font-size: 1rem; margin: 1rem 0 .3rem; }
    .boleta-hoja .campo p { margin: .2rem 0; }
    .boleta-hoja .suave { color: #777; }
    .boleta-hoja .asistencia { margin: 1rem 0; }
    .boleta-hoja footer { display: flex; justify-content: space-around; gap: 2rem; margin-top: 3.5rem; }
    .boleta-hoja footer div { text-align: center; font-size: .85rem; width: 14rem; }
    .boleta-hoja footer span { display: block; border-top: 1px solid #1d1d1b; margin-bottom: .3rem; }
    .boleta-hoja .nota { margin-top: 1.5rem; font-size: .72rem; color: #777; }
    @media print {
      html, body { background: #fff !important; }
      body * { visibility: hidden !important; }
      .boleta-hoja, .boleta-hoja * { visibility: visible !important; }
      .boleta-hoja { position: absolute; left: 0; top: 0; width: 100%; max-width: none; border: 0; padding: 0; }
      @page { size: letter; margin: 1.5cm; }
    }
  `],
})
export class BoletaPage {
  readonly slug = input.required<string>();
  readonly alumno = input.required<string>();

  private readonly api = inject(EscolarApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly reprobada = reprobada;
  protected readonly texto = calificacionTexto;

  protected readonly boleta = rxResource({
    params: () => ({ slug: this.slug(), id: Number(this.alumno()) }),
    stream: ({ params }) => this.api.boleta(params.slug, params.id),
  });
  protected readonly b = computed(() => (this.boleta.hasValue() ? this.boleta.value() : undefined));
  /** En primaria y más: las observaciones escritas, "Materia (periodo): texto". */
  protected readonly conObservaciones = computed(() => {
    const b = this.b();
    if (!b?.numerica) return [];
    return b.materias.flatMap((m) => m.observaciones.map((o, i) => (o ? `${m.materia} (${b.periodos[i]}): ${o}` : null)))
      .filter((x): x is string => !!x);
  });

  protected imprimir(): void {
    window.print();
  }
}
