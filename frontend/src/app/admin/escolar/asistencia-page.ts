import { DatePipe } from '@angular/common';
import { Component, computed, inject, input, linkedSignal, signal } from '@angular/core';
import { rxResource } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { of } from 'rxjs';
import { AdminApi } from '../admin.api';
import { mensajeDeError } from '../autorizacion';
import { NegocioTabs } from '../negocios/negocio-tabs';
import { ESTADOS_ASISTENCIA, EstadoAsistencia, Falta, PaseDeLista, avisoDeFalta, resumenLista } from './academico.model';
import { enlaceWhatsApp } from './cobranza-page';
import { EscolarApi } from './escolar.api';
import { ESTILOS_ESCOLAR } from './escolar.estilos';
import { hoyEnMexico, telefonoLegible, valorSiHay } from './escolar.model';

/** Pase de lista de un grupo en un día, y las faltas y retardos de ese día en toda la escuela. */
@Component({
  selector: 'app-asistencia-page',
  imports: [NegocioTabs, RouterLink, DatePipe],
  template: `
    @if (!personal()) { <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="escolar-asistencia" /> }
    <header class="escolar-cabeza"><h2 class="subtitulo">Asistencia</h2>
      <p class="guia"><strong>A</strong> asistencia · <strong>F</strong> falta · <strong>R</strong> retardo · <strong>J</strong> falta justificada.
        Vuelve a tocar una letra para quitarla. El total del ciclo sale en la boleta y en el portal de los papás.</p></header>

    <div class="filtros">
      <label>Grupo
        <select [value]="grupo() ?? ''" (change)="grupo.set(+$any($event.target).value || null)">
          <option value="">Elige…</option>
          @for (g of misGrupos(); track g.grupoId) { <option [value]="g.grupoId" [selected]="g.grupoId === grupo()">{{ g.grupo }}</option> }
        </select>
      </label>
      <label>Día <input type="date" [max]="hoy" [value]="fecha()" (input)="fecha.set($any($event.target).value || hoy)" /></label>
    </div>

    @if (l(); as l) {
      <section class="ficha" aria-labelledby="t-lista">
        <div class="entre"><h3 id="t-lista">{{ l.grupo }} · {{ l.fecha | date: "EEEE d 'de' MMMM" }}</h3>
          <span class="ayuda">{{ conLista(l) }} de {{ l.alumnos.length }} con lista</span></div>
        <ul class="lista pase">
          @for (r of l.alumnos; track r.alumnoId) {
            <li>
              <span>{{ r.alumno }}</span>
              <span class="letras" role="group" [attr.aria-label]="'Asistencia de ' + r.alumno">
                @for (e of estados; track e.clave) {
                  <button type="button" [class]="'estado ' + e.clave.toLowerCase()" [title]="e.nombre"
                          [attr.aria-pressed]="estado(r.alumnoId, r.estado) === e.clave" (click)="marcar(r.alumnoId, e.clave, r.estado)">{{ e.corto }}</button>
                }
              </span>
            </li>
          } @empty {
            <li class="ayuda">El grupo no tiene alumnos inscritos.</li>
          }
        </ul>
        @if (error(); as e) { <p class="error" role="alert">{{ e }}</p> }
        @if (guardado()) { <p class="exito" role="status">Lista guardada.</p> }
        @if (l.alumnos.length) {
          <p class="ayuda">{{ resumen(l) }}</p>
          <div class="acciones">
            <button type="button" class="btn" (click)="todosPresentes(l)">Los demás, presentes</button>
            <button type="button" class="btn primario" [disabled]="ocupado()" (click)="guardar(l)">Guardar lista</button>
          </div>
        }
      </section>
    } @else if (lista.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    }

    @if (personal() && !misGrupos().length && !grupos.isLoading()) {
      <p class="ayuda">Todavía no tienes grupos asignados. Pídele al encargado de la escuela que te asigne los tuyos.</p>
    }

    @if (!personal()) {
    <section class="ficha" aria-labelledby="t-faltas">
      <h3 id="t-faltas">Faltas y retardos del {{ fecha() | date: "d 'de' MMMM" }} en la escuela</h3>
      <ul class="lista">
        @for (f of faltas.value() ?? []; track f.alumnoId) {
          <li>
            <div><a [routerLink]="['/admin/negocios', slug(), 'escolar', 'alumnos', f.alumnoId]">{{ f.alumno }}</a>
              <span class="chip-escolar" [class.alerta]="f.estado === 'FALTA'" [class.oro]="f.estado === 'RETARDO'">{{ f.estado === 'FALTA' ? 'Falta' : 'Retardo' }}</span>
              <small>{{ f.grupo }}@if (f.tutor) { · {{ f.tutor }} {{ telefono(f.telefono) }} }@if (f.nota) { · {{ f.nota }} }</small></div>
            @if (aviso(f); as url) { <a class="btn wa" [href]="url" target="_blank" rel="noopener">Avisar por WhatsApp</a> }
          </li>
        } @empty {
          <li class="ayuda">Sin faltas ni retardos registrados ese día.</li>
        }
      </ul>
    </section>
    }
  `,
  styles: [ESTILOS_ESCOLAR, `
    .entre { display: flex; flex-wrap: wrap; justify-content: space-between; align-items: baseline; gap: .3rem 1rem; }
    .entre h3::first-letter { text-transform: uppercase; }
    .lista.pase { gap: 0; }
    .lista.pase li { flex-wrap: nowrap; padding: .55rem 0; border: 0; border-bottom: 1px solid var(--linea); border-radius: 0; }
    .letras { flex: none; display: inline-flex; gap: .3rem; }
    .estado { width: 2.75rem; height: 2.75rem; border-radius: .7rem; border: 2px solid var(--linea); background: var(--superficie);
              font: inherit; font-weight: 700; cursor: pointer; color: var(--tinta); }
    .estado[aria-pressed="true"] { color: #fff; }
    .estado[aria-pressed="true"].presente { background: #1f7a52; border-color: #1f7a52; }
    .estado[aria-pressed="true"].falta { background: #c62828; border-color: #c62828; }
    .estado[aria-pressed="true"].retardo { background: #a15c00; border-color: #a15c00; }
    .estado[aria-pressed="true"].justificada { background: #1e5bb8; border-color: #1e5bb8; }
    .acciones { display: flex; flex-wrap: wrap; justify-content: space-between; gap: .6rem; }
    @media (max-width: 26rem) { .letras { gap: .2rem; } .estado { width: 2.5rem; } }
  `],
})
export class AsistenciaPage {
  readonly slug = input.required<string>();
  /** Pantalla del maestro (/admin/escuela/…): sin el menú del negocio ni las faltas de toda la escuela. */
  readonly personal = input(false);

  private readonly admin = inject(AdminApi);
  private readonly api = inject(EscolarApi);
  protected readonly mensaje = mensajeDeError;
  protected readonly estados = ESTADOS_ASISTENCIA;
  protected readonly telefono = telefonoLegible;
  protected readonly hoy = hoyEnMexico();

  protected readonly negocio = rxResource({
    params: () => (this.personal() ? undefined : this.slug()),
    stream: ({ params }) => this.admin.negocio(params),
  });
  protected readonly grupos = rxResource({ params: () => this.slug(), stream: ({ params }) => this.api.misGrupos(params) });
  protected readonly misGrupos = computed(() => valorSiHay(this.grupos) ?? []);
  /** De entrada, el primer grupo de quien entra. */
  protected readonly grupo = linkedSignal<number | null>(() => this.misGrupos()[0]?.grupoId ?? null);
  protected readonly fecha = signal(this.hoy);
  protected readonly lista = rxResource({
    params: () => ({ slug: this.slug(), g: this.grupo(), f: this.fecha() }),
    stream: ({ params }) => (params.g ? this.api.paseDeLista(params.slug, params.g, params.f) : of(undefined)),
  });
  protected readonly l = computed(() => valorSiHay(this.lista));
  protected readonly faltas = rxResource({
    params: () => (this.personal() ? undefined : { slug: this.slug(), f: this.fecha() }),
    stream: ({ params }) => this.api.faltas(params.slug, params.f),
  });

  /** Lo marcado desde que se cargó la lista: alumno → estado (null = sin pasar). */
  private readonly marcas = linkedSignal<Record<number, EstadoAsistencia | null>>(() => {
    void this.lista.value();
    return {};
  });
  protected readonly ocupado = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly guardado = signal(false);

  protected estado(alumno: number, original: EstadoAsistencia | null): EstadoAsistencia | null {
    const m = this.marcas();
    return alumno in m ? m[alumno] : original;
  }

  protected marcar(alumno: number, e: EstadoAsistencia, original: EstadoAsistencia | null): void {
    const nuevo = this.estado(alumno, original) === e ? null : e;
    this.marcas.update((m) => ({ ...m, [alumno]: nuevo }));
    this.guardado.set(false);
  }

  protected todosPresentes(l: PaseDeLista): void {
    const m = { ...this.marcas() };
    for (const r of l.alumnos) {
      if (this.estado(r.alumnoId, r.estado) === null) m[r.alumnoId] = 'PRESENTE';
    }
    this.marcas.set(m);
    this.guardado.set(false);
  }

  protected resumen(l: PaseDeLista): string {
    return resumenLista(l.alumnos.map((r) => ({ estado: this.estado(r.alumnoId, r.estado) })));
  }

  protected conLista(l: PaseDeLista): number {
    return l.alumnos.filter((r) => this.estado(r.alumnoId, r.estado) !== null).length;
  }

  protected aviso(f: Falta): string | null {
    return enlaceWhatsApp(f.telefono, avisoDeFalta(f, this.negocio.value()?.nombre ?? 'la escuela', this.fecha()));
  }

  protected guardar(l: PaseDeLista): void {
    const registros = l.alumnos.map((r) => ({ alumnoId: r.alumnoId, estado: this.estado(r.alumnoId, r.estado), nota: r.nota }));
    this.error.set(null);
    this.ocupado.set(true);
    this.api.guardarAsistencia(this.slug(), l.grupoId, l.fecha, registros).subscribe({
      next: (nueva) => {
        this.lista.set(nueva);
        if (!this.personal()) this.faltas.reload();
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
