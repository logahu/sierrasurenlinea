import { Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { concat, forkJoin, last, of } from 'rxjs';
import { mensajeDeError } from '../autorizacion';
import { CapturaCalificaciones, Materia, calificacionTexto, leerCalificacion, promedioTruncado, reprobada } from './academico.model';
import { EscolarApi } from './escolar.api';
import { ESTILOS_ESCOLAR } from './escolar.estilos';
import { valorSiHay } from './escolar.model';

/** Lo tecleado en el cuadro: "materia-alumno" → texto. */
export type Tecleado = Record<string, string>;
interface CambiosDeMateria { captura: CapturaCalificaciones; calificaciones: { alumnoId: number; valor: number | null; observacion: string | null }[] }

/** Solo lo que cambió, por materia (la observación se conserva), o el primer error. */
export function cambiosDelCuadro(capturas: CapturaCalificaciones[], tecleado: Tecleado):
  { ok: true; cambios: CambiosDeMateria[] } | { ok: false; error: string } {
  const cambios: CambiosDeMateria[] = [];
  for (const captura of capturas) {
    const calificaciones = [];
    for (const r of captura.alumnos) {
      const texto = tecleado[`${captura.materiaId}-${r.alumnoId}`];
      if (texto === undefined) continue;
      const valor = leerCalificacion(texto);
      if (Number.isNaN(valor)) {
        return { ok: false, error: `${captura.materia} de ${r.alumno}: debe ir de 5 a 10 con a lo más un decimal.` };
      }
      if (valor !== r.valor) calificaciones.push({ alumnoId: r.alumnoId, valor, observacion: r.observacion });
    }
    if (calificaciones.length) cambios.push({ captura, calificaciones });
  }
  return { ok: true, cambios };
}

/** Todas las materias de un grupo en un periodo, con el promedio de cada alumno, como en la boleta. */
@Component({
  selector: 'app-cuadro-calificaciones',
  imports: [RouterLink],
  template: `
    @if (capturas(); as cs) {
      <section class="ficha" aria-labelledby="t-cuadro">
        <h3 id="t-cuadro">{{ cs[0].grupo }} · {{ cs[0].periodo }} @if (cerrado()) { <span class="chip-escolar">Cerrado</span> }</h3>
        <form (submit)="$event.preventDefault(); guardar(cs)">
          <div class="desplazable" tabindex="0" role="region" aria-label="Cuadro de calificaciones">
            <table class="tabla-escolar cuadro">
              <thead><tr><th scope="col">Alumno</th>@for (c of cs; track c.materiaId) { <th scope="col" class="num">{{ c.materia }}</th> }<th scope="col" class="num">Promedio</th></tr></thead>
              <tbody>
                @for (r of cs[0].alumnos; track r.alumnoId) {
                  <tr>
                    <th scope="row">@if (boletas()) { <a [routerLink]="['/admin/negocios', slug(), 'escolar', 'alumnos', r.alumnoId, 'boleta']" title="Ver boleta">{{ r.alumno }}</a> }
                      @else { {{ r.alumno }} }</th>
                    @for (c of cs; track c.materiaId) {
                      <td class="num"><input inputmode="decimal" maxlength="4" autocomplete="off" [disabled]="c.cerrado" [value]="texto(c, r.alumnoId)"
                        [class.baja]="reprobada(numero(c, r.alumnoId))" [attr.aria-invalid]="invalida(c, r.alumnoId)"
                        [attr.aria-label]="c.materia + ' de ' + r.alumno" (input)="teclear(c, r.alumnoId, $any($event.target).value)" /></td>
                    }
                    <td class="num"><strong [class.rojo]="reprobada(promedio(cs, r.alumnoId))">{{ mostrar(promedio(cs, r.alumnoId)) }}</strong></td>
                  </tr>
                } @empty { <tr><td [attr.colspan]="cs.length + 2" class="ayuda">El grupo no tiene alumnos inscritos.</td></tr> }
              </tbody>
            </table>
          </div>
          @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
          @if (guardado()) { <p class="exito" role="status">Calificaciones guardadas.</p> }
          @if (!cerrado() && cs[0].alumnos.length) {
            <div class="acciones"><span class="ayuda">Del 5 al 10, con un decimal. Para escribir observaciones elige una materia.</span>
              <button type="submit" class="btn primario" [disabled]="ocupado() || !hayCambios()">Guardar calificaciones</button></div>
          }
        </form>
      </section>
    } @else if (datos.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    } @else { <p class="ayuda" role="status">Cargando…</p> }
  `,
  styles: [ESTILOS_ESCOLAR, `
    :host { display: block; }
    form { display: grid; gap: .8rem; }
    form > * { min-width: 0; margin: 0; }
    .cuadro th.num { white-space: normal; vertical-align: bottom; min-width: 5rem; }
    .cuadro tbody th { min-width: 9.5rem; color: var(--tinta); font-size: .95rem; font-weight: 400; background: var(--superficie); }
    .cuadro thead th:first-child, .cuadro tbody th { position: sticky; left: 0; z-index: 1; background: var(--superficie); }
    .cuadro td.num input { width: 3.9rem; padding: .4rem .3rem; text-align: center; }
    .cuadro td.num input.baja { color: light-dark(#c0392b, #ff8a7c); font-weight: 700; }
    .cuadro td.num input[aria-invalid='true'] { border-color: #c0392b; outline: 2px solid #c0392b; }
    .acciones { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: center; gap: .6rem; }
    @media (max-width: 37.5rem) { .cuadro tbody th { min-width: 7rem; max-width: 7.5rem; font-size: .88rem; } }
  `],
})
export class CuadroCalificaciones {
  readonly slug = input.required<string>();
  readonly grupo = input.required<number>();
  readonly periodo = input.required<number>();
  readonly materias = input.required<Materia[]>();
  /** Los nombres llevan a la boleta (la dirección; el maestro no la abre). */
  readonly boletas = input(false);

  private readonly api = inject(EscolarApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly mostrar = calificacionTexto;
  protected readonly reprobada = reprobada;

  protected readonly datos = rxResource({
    params: () => ({ slug: this.slug(), g: this.grupo(), p: this.periodo(), m: this.materias().map((m) => m.id) }),
    stream: ({ params }) => (params.m.length ? forkJoin(params.m.map((m) => this.api.captura(params.slug, params.g, m, params.p))) : of([])),
  });
  protected readonly capturas = computed(() => { const c = valorSiHay(this.datos); return c?.length ? c : undefined; });
  protected readonly cerrado = computed(() => !!this.capturas()?.some((c) => c.cerrado));
  private readonly tecleado = linkedSignal<Tecleado>(() => { void this.capturas(); return {}; });
  protected readonly hayCambios = computed(() => Object.keys(this.tecleado()).length > 0);
  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly guardado = signal(false);

  protected texto(c: CapturaCalificaciones, alumno: number): string {
    const v = c.alumnos.find((r) => r.alumnoId === alumno)?.valor;
    return this.tecleado()[`${c.materiaId}-${alumno}`] ?? (v == null ? '' : v.toFixed(1));
  }

  protected numero(c: CapturaCalificaciones, alumno: number): number | null {
    const n = leerCalificacion(this.texto(c, alumno));
    return Number.isNaN(n) ? null : n;
  }

  protected invalida(c: CapturaCalificaciones, alumno: number): boolean | null {
    return Number.isNaN(leerCalificacion(this.texto(c, alumno))) || null;
  }

  protected promedio(cs: CapturaCalificaciones[], alumno: number): number | null {
    return promedioTruncado(cs.map((c) => this.numero(c, alumno)));
  }

  protected teclear(c: CapturaCalificaciones, alumno: number, texto: string): void {
    this.tecleado.update((t) => ({ ...t, [`${c.materiaId}-${alumno}`]: texto }));
    this.guardado.set(false);
    this.error.set(null);
  }

  protected guardar(cs: CapturaCalificaciones[]): void {
    const r = cambiosDelCuadro(cs, this.tecleado());
    if (!r.ok) {
      this.error.set(r.error);
      return;
    }
    this.error.set(null);
    this.ocupado.set(true);
    const envios = r.cambios.map((x) => this.api.guardarCalificaciones(this.slug(), x.captura.grupoId, x.captura.materiaId, x.captura.periodoId, x.calificaciones));
    // Una por una: si alguna falla, lo ya guardado queda y lo tecleado no se pierde.
    concat(...envios, of(null)).pipe(last()).subscribe({
      next: () => {
        this.ocupado.set(false);
        this.guardado.set(true);
        this.datos.reload();
      },
      error: (e: unknown) => {
        this.ocupado.set(false);
        this.error.set(mensajeDeError(e));
      },
    });
  }
}
