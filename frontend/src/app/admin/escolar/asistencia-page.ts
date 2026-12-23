import { Component, inject, input, linkedSignal, signal } from '@angular/core';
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
import { hoyEnMexico, telefonoLegible } from './escolar.model';

/** Pase de lista de un grupo en un día, y las faltas y retardos de ese día en toda la escuela. */
@Component({
  selector: 'app-asistencia-page',
  imports: [NegocioTabs, RouterLink],
  template: `
    @if (!personal()) { <app-negocio-tabs [slug]="slug()" [negocio]="negocio.value()" seccion="escolar-asistencia" /> }
    <header class="escolar-cabeza"><h2 class="subtitulo">Asistencia</h2></header>

    <section class="ficha">
      <div class="formulario">
        <label>Grupo
          <select [value]="grupo() ?? ''" (change)="grupo.set(+$any($event.target).value || null)">
            <option value="">Elige…</option>
            @for (g of grupos.value() ?? []; track g.grupoId) { <option [value]="g.grupoId">{{ g.grupo }}</option> }
          </select>
        </label>
        <label>Día <input type="date" [max]="hoy" [value]="fecha()" (input)="fecha.set($any($event.target).value || hoy)" /></label>
      </div>
    </section>

    @if (lista.value(); as l) {
      <section class="ficha" aria-labelledby="t-lista">
        <h3 id="t-lista">{{ l.grupo }} · {{ l.fecha }}</h3>
        <div class="acciones-lista">
          <button type="button" class="btn" (click)="todosPresentes(l)">Los demás, presentes</button>
          <span class="ayuda">{{ resumen(l) }}</span>
        </div>
        <ul class="lista pase">
          @for (r of l.alumnos; track r.alumnoId) {
            <li>
              <span>{{ r.alumno }}</span>
              <span class="estados" role="group" [attr.aria-label]="'Asistencia de ' + r.alumno">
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
          <div class="acciones"><button type="button" class="btn primario" [disabled]="ocupado()" (click)="guardar(l)">Guardar lista</button></div>
        }
        <p class="ayuda">P presente · F falta · R retardo · J falta justificada. Vuelve a tocar un botón para quitarlo.</p>
      </section>
    } @else if (lista.error(); as e) {
      <p class="error" role="alert">{{ mensaje(e) }}</p>
    }

    @if (personal() && !(grupos.value() ?? []).length && !grupos.isLoading()) {
      <p class="ayuda">Todavía no tienes grupos asignados. Pídele al encargado de la escuela que te asigne los tuyos.</p>
    }

    @if (!personal()) {
    <section class="ficha" aria-labelledby="t-faltas">
      <h3 id="t-faltas">Faltas y retardos del {{ fecha() }} en la escuela</h3>
      <ul class="lista">
        @for (f of faltas.value() ?? []; track f.alumnoId) {
          <li>
            <div><a [routerLink]="['/admin/negocios', slug(), 'escolar', 'alumnos', f.alumnoId]">{{ f.alumno }}</a>
              <span class="chip-escolar" [class.alerta]="f.estado === 'FALTA'">{{ f.estado === 'FALTA' ? 'Falta' : 'Retardo' }}</span>
              <small>{{ f.grupo }}@if (f.tutor) { · {{ f.tutor }} {{ telefono(f.telefono) }} }@if (f.nota) { · {{ f.nota }} }</small></div>
            @if (aviso(f); as url) { <a class="btn" [href]="url" target="_blank" rel="noopener">Avisar por WhatsApp</a> }
          </li>
        } @empty {
          <li class="ayuda">Sin faltas ni retardos registrados ese día.</li>
        }
      </ul>
    </section>
    }
  `,
  styles: [ESTILOS_ESCOLAR, `
    .acciones-lista { display: flex; flex-wrap: wrap; align-items: center; gap: .8rem; margin-bottom: .6rem; }
    .estados { display: inline-flex; gap: .3rem; }
    .estado { width: 2.4rem; height: 2.4rem; border-radius: 50%; border: 1px solid var(--linea); background: var(--superficie);
              font-weight: 700; cursor: pointer; color: var(--tinta-suave); }
    .estado[aria-pressed="true"].presente { background: var(--panel-acento); border-color: var(--panel-acento); color: #fff; }
    .estado[aria-pressed="true"].falta { background: #b02a37; border-color: #b02a37; color: #fff; }
    .estado[aria-pressed="true"].retardo { background: #c27c0e; border-color: #c27c0e; color: #fff; }
    .estado[aria-pressed="true"].justificada { background: #5b6b8c; border-color: #5b6b8c; color: #fff; }
    .acciones { display: flex; justify-content: flex-end; margin-top: .8rem; }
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
  protected readonly grupo = signal<number | null>(null);
  protected readonly fecha = signal(this.hoy);
  protected readonly lista = rxResource({
    params: () => ({ slug: this.slug(), g: this.grupo(), f: this.fecha() }),
    stream: ({ params }) => (params.g ? this.api.paseDeLista(params.slug, params.g, params.f) : of(undefined)),
  });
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
