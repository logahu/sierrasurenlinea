import { Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { of } from 'rxjs';
import { AdminApi } from '../admin.api';
import { mensajeDeError } from '../autorizacion';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { CapturaCalificaciones, leerCalificacion, reprobada } from './academico.model';
import { EscolarApi } from './escolar.api';
import { ESTILOS_ESCOLAR } from './escolar.estilos';

interface Celda { valor: string; observacion: string }

/** Lo que se va a guardar, o el primer error: calificaciones fuera de 5–10 o con más de un decimal. */
export function revisarCaptura(c: CapturaCalificaciones, celdas: Record<number, Celda>):
  { ok: true; calificaciones: { alumnoId: number; valor: number | null; observacion: string | null }[] } | { ok: false; error: string } {
  const calificaciones = [];
  for (const r of c.alumnos) {
    const celda = celdas[r.alumnoId] ?? { valor: r.valor?.toString() ?? '', observacion: r.observacion ?? '' };
    const valor = c.numerica ? leerCalificacion(celda.valor) : null;
    if (valor !== null && Number.isNaN(valor)) {
      return { ok: false, error: `La calificación de ${r.alumno} debe ir de 5 a 10 con a lo más un decimal.` };
    }
    calificaciones.push({ alumnoId: r.alumnoId, valor, observacion: celda.observacion.trim() || null });
  }
  return { ok: true, calificaciones };
}

/** Captura de calificaciones de un grupo en una materia y un periodo (en preescolar, observaciones). */
@Component({
  selector: 'app-calificaciones-page',
  imports: [NegocioTabs],
  template: `
    @if (!personal()) { <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="escolar-calificaciones" /> }
    <header class="escolar-cabeza"><h2 class="subtitulo">Calificaciones</h2></header>

    <section class="ficha">
      <div class="formulario">
        <label>Grupo
          <select [value]="grupo() ?? ''" (change)="grupo.set(+$any($event.target).value || null)">
            <option value="">Elige…</option>
            @for (g of grupos.value() ?? []; track g.grupoId) { <option [value]="g.grupoId">{{ g.grupo }}</option> }
          </select>
        </label>
        <label>Materia
          <select [value]="materia() ?? ''" (change)="materia.set(+$any($event.target).value || null)" [disabled]="!grupo()">
            <option value="">Elige…</option>
            @for (m of materias(); track m.id) { <option [value]="m.id">{{ m.nombre }}</option> }
          </select>
        </label>
        <label>Periodo
          <select [value]="periodo() ?? ''" (change)="periodo.set(+$any($event.target).value || null)">
            <option value="">Elige…</option>
            @for (p of periodos.value() ?? []; track p.id) { <option [value]="p.id">{{ p.nombre }}{{ p.cerrado ? ' (cerrado)' : '' }}</option> }
          </select>
        </label>
      </div>
      @if (personal() && !(grupos.value() ?? []).length && !grupos.isLoading()) {
        <p class="ayuda">Todavía no tienes grupos asignados. Pídele al encargado de la escuela que te asigne los tuyos.</p>
      }
      @if (grupo() && !materias().length) {
        <p class="ayuda">{{ personal() ? 'No tienes materias de este grupo a tu cargo.' : 'Este grado no tiene materias: agrégalas en «Materias y periodos».' }}</p>
      }
      @if (!(periodos.value() ?? []).length && !periodos.isLoading()) {
        <p class="ayuda">{{ personal() ? 'El ciclo actual todavía no tiene periodos de evaluación.' : 'El ciclo actual no tiene periodos: créalos en «Materias y periodos».' }}</p>
      }
    </section>

    @if (captura.value(); as c) {
      <section class="ficha" aria-labelledby="t-captura">
        <h3 id="t-captura">{{ c.materia }} · {{ c.grupo }} · {{ c.periodo }}
          @if (c.cerrado) { <span class="chip-escolar">Cerrado</span> }</h3>
        @if (!c.numerica) { <p class="ayuda">En preescolar se escriben observaciones, no calificaciones.</p> }
        <form (submit)="$event.preventDefault(); guardar(c)">
          <div class="desplazable">
            <table class="tabla-escolar">
              <thead><tr><th>#</th><th>Alumno</th>@if (c.numerica) { <th class="num">Calificación</th> }<th>Observación</th></tr></thead>
              <tbody>
                @for (r of c.alumnos; track r.alumnoId; let i = $index) {
                  <tr [class.vencido]="c.numerica && reprobada(numero(celda(r.alumnoId, r.valor, r.observacion).valor))">
                    <td>{{ i + 1 }}</td>
                    <td>{{ r.alumno }}</td>
                    @if (c.numerica) {
                      <td class="num"><input class="cal" inputmode="decimal" maxlength="4" [disabled]="c.cerrado"
                        [attr.aria-label]="'Calificación de ' + r.alumno"
                        [value]="celda(r.alumnoId, r.valor, r.observacion).valor"
                        (input)="cambiar(r.alumnoId, 'valor', $any($event.target).value)" /></td>
                    }
                    <td><input class="obs" maxlength="300" [disabled]="c.cerrado" [attr.aria-label]="'Observación de ' + r.alumno"
                        [value]="celda(r.alumnoId, r.valor, r.observacion).observacion"
                        (input)="cambiar(r.alumnoId, 'observacion', $any($event.target).value)" /></td>
                  </tr>
                } @empty {
                  <tr><td colspan="4" class="ayuda">El grupo no tiene alumnos inscritos.</td></tr>
                }
              </tbody>
            </table>
          </div>
          @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
          @if (guardado()) { <p class="exito" role="status">Calificaciones guardadas.</p> }
          @if (!c.cerrado && c.alumnos.length) {
            <div class="acciones"><button type="submit" class="btn primario" [disabled]="ocupado()">Guardar calificaciones</button></div>
          }
        </form>
      </section>
    } @else if (captura.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    }
  `,
  styles: [ESTILOS_ESCOLAR, `
    .cal { width: 4.5rem; text-align: right; }
    .obs { width: 100%; min-width: 12rem; }
    form .acciones { margin-top: .8rem; display: flex; justify-content: flex-end; }
  `],
})
export class CalificacionesPage {
  readonly slug = input.required<string>();
  /** Pantalla del maestro (/admin/escuela/…): sin el menú del negocio; solo sus grupos y materias. */
  readonly personal = input(false);

  private readonly admin = inject(AdminApi);
  private readonly api = inject(EscolarApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly reprobada = reprobada;

  protected readonly negocio = rxResource({
    params: () => (this.personal() ? undefined : this.slug()),
    stream: ({ params }) => this.admin.negocio(params),
  });
  protected readonly grupos = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.misGrupos(params) });
  protected readonly periodos = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.periodos(params) });
  protected readonly grupo = signal<number | null>(null);
  private readonly grupoElegido = computed(() => (this.grupos.value() ?? []).find((g) => g.grupoId === this.grupo()));
  /** Las materias que quien entra puede calificar en el grupo elegido. */
  protected readonly materias = computed(() => (this.grupoElegido()?.materias ?? []).filter((m) => m.activa));
  protected readonly materia = linkedSignal<number | null>(() => {
    void this.grupo();
    return null;
  });
  protected readonly periodo = linkedSignal<number | null>(() => {
    const lista = this.periodos.value() ?? [];
    return (lista.find((p) => !p.cerrado) ?? lista[0])?.id ?? null;
  });
  protected readonly captura = rxResource({
    params: () => ({ slug: this.slug(), g: this.grupo(), m: this.materia(), p: this.periodo() }),
    stream: ({ params }) => (params.g && params.m && params.p ? this.api.captura(params.slug, params.g, params.m, params.p) : of(undefined)),
  });

  /** Lo que se ha tecleado (por alumno) desde que se cargó la captura. */
  private readonly celdas = linkedSignal<Record<number, Celda>>(() => {
    void this.captura.value();
    return {};
  });
  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly guardado = signal(false);

  protected celda(alumno: number, valor: number | null, observacion: string | null): Celda {
    return this.celdas()[alumno] ?? { valor: valor?.toString() ?? '', observacion: observacion ?? '' };
  }

  protected numero(texto: string): number | null {
    const n = leerCalificacion(texto);
    return n === null || Number.isNaN(n) ? null : n;
  }

  protected cambiar(alumno: number, campo: keyof Celda, texto: string): void {
    const r = this.captura.value()?.alumnos.find((x) => x.alumnoId === alumno);
    const actual = this.celda(alumno, r?.valor ?? null, r?.observacion ?? null);
    this.celdas.update((c) => ({ ...c, [alumno]: { ...actual, [campo]: texto } }));
    this.guardado.set(false);
  }

  protected guardar(c: CapturaCalificaciones): void {
    const revision = revisarCaptura(c, this.celdas());
    if (!revision.ok) {
      this.error.set(revision.error);
      return;
    }
    this.error.set(null);
    this.ocupado.set(true);
    this.api.guardarCalificaciones(this.slug(), c.grupoId, c.materiaId, c.periodoId, revision.calificaciones).subscribe({
      next: (nueva) => {
        this.captura.set(nueva);
        this.ocupado.set(false);
        this.guardado.set(true);
      },
      error: (e) => {
        this.error.set(mensajeDeError(e));
        this.ocupado.set(false);
      },
    });
  }
}
